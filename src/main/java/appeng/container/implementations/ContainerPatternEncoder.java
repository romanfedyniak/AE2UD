package appeng.container.implementations;

import javax.annotation.Nullable;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.implementations.guiobjects.IGuiItemObject;
import appeng.api.networking.security.IActionHost;
import appeng.api.patterns.PatternEncodingMode;
import appeng.api.patterns.PatternEncodingModes;
import appeng.api.patterns.PatternGrid;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.ITerminalHost;
import appeng.api.storage.MEStorage;
import appeng.container.ContainerNull;
import appeng.container.guisync.GuiSync;
import appeng.container.slot.AppEngSlot;
import appeng.container.slot.IOptionalSlotHost;
import appeng.container.slot.OptionalSlotFake;
import appeng.container.slot.SlotFakeCraftingMatrix;
import appeng.container.slot.SlotFakePatternGrid;
import appeng.container.slot.SlotFakeProcessingGrid;
import appeng.container.slot.SlotPatternTerm;
import appeng.container.slot.SlotPlayerHotBar;
import appeng.container.slot.SlotPlayerInv;
import appeng.container.slot.SlotRestrictedInput;
import appeng.core.sync.packets.PacketPatternSlot;
import appeng.helpers.IContainerCraftingPacket;
import appeng.helpers.PatternHelper;
import appeng.helpers.PatternUpload;
import appeng.helpers.encoding.CraftingEncodingMode;
import appeng.helpers.encoding.EncoderGrids;
import appeng.helpers.encoding.IProcessingEncodingHost;
import appeng.helpers.encoding.ProcessingEncodingMode;
import appeng.items.storage.ItemViewCell;
import appeng.me.helpers.MachineSource;
import appeng.parts.reporting.AbstractPartEncoder;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.util.InventoryAdaptor;
import appeng.util.Platform;
import appeng.util.helpers.ItemHandlerUtil;
import appeng.util.inv.AdaptorItemHandler;
import appeng.util.inv.IAEAppEngInventory;
import appeng.util.inv.InvOperation;
import appeng.util.inv.WrapperCursorItemHandler;
import appeng.helpers.patternmultiplier.IPatternMultiplierPanelHost;
import appeng.helpers.patternmultiplier.PatternMultiplierHost;
import appeng.helpers.patternmultiplier.PatternMultiplierPanel;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public abstract class ContainerPatternEncoder extends ContainerMEMonitorable implements IPatternMultiplierPanelHost, IAEAppEngInventory, IOptionalSlotHost, IContainerCraftingPacket, IProcessingEncodingHost {

    @Nullable
    protected PatternMultiplierHost patternMultiplier;

    private static AEItemKey blankPatternKey;

    protected AbstractPartEncoder patternTerminal = null;

    protected IGuiItemObject iGuiItemObject = null;

    final AppEngInternalInventory cOut = new AppEngInternalInventory(null, 1);

    protected IItemHandler crafting;
    protected IItemHandler processing;
    protected SlotPatternTerm craftSlot;
    protected SlotRestrictedInput patternSlotIN;
    public SlotRestrictedInput patternSlotOUT;
    protected IRecipe currentRecipe;

    protected SlotFakeCraftingMatrix[] craftingSlots;
    protected SlotFakeProcessingGrid[] processingSlots;
    protected OptionalSlotFake[] outputSlots;

    /** The grids of addon modes on a terminal without a part to keep them; see {@link #getEncodingGrid}. */
    protected EncoderGrids modeGrids;

    /** The ghost slots of each addon mode, by grid, shown while that mode is the one on screen. */
    private final Map<ResourceLocation, Map<String, List<Slot>>> modeSlots = new LinkedHashMap<>();

    /**
     * Set when the crafting matrix changed and the result is stale. The server pushes one packet per slot
     * when the terminal opens, and each of those used to cost a walk of the whole recipe registry.
     */
    private boolean outputDirty = false;

    @GuiSync(97)
    public String encodingMode = PatternEncodingModes.CRAFTING.toString();
    @GuiSync(96)
    public boolean substitute = false;
    @GuiSync(95)
    public boolean substituteFluids = false;
    @GuiSync(94)
    public boolean inverted = false;
    /** See {@link AbstractPartEncoder#getPatternLoads()}; mirrored here so the screen can watch it. */
    @GuiSync(93)
    public int patternLoads = 0;
    /** Whether the upload button has a pattern to take back. About the player, not about the terminal. */
    @GuiSync(92)
    public boolean canUndoUpload = false;

    protected ContainerPatternEncoder(InventoryPlayer ip, ITerminalHost monitorable, boolean bindInventory) {
        super(ip, monitorable, bindInventory);
        patternTerminal = (AbstractPartEncoder) monitorable;
    }

    protected ContainerPatternEncoder(InventoryPlayer ip, ITerminalHost monitorable, IGuiItemObject iGuiItemObject, boolean bindInventory) {
        super(ip, monitorable, iGuiItemObject, bindInventory);
        if (monitorable instanceof AbstractPartEncoder) {
            patternTerminal = (AbstractPartEncoder) monitorable;
        }
        this.iGuiItemObject = iGuiItemObject;
    }

    @Override
    public ItemStack transferStackInSlot(final EntityPlayer p, final int idx) {
        if (Platform.isClient()) {
            return ItemStack.EMPTY;
        }
        if (this.inventorySlots.get(idx) instanceof SlotPlayerInv || this.inventorySlots.get(idx) instanceof SlotPlayerHotBar) {
            final AppEngSlot clickSlot = (AppEngSlot) this.inventorySlots.get(idx); // require AE SLots!
            final ItemStack itemStack = clickSlot.getStack();

            // The slot fills before the network does. Reached through the slot rather than through the
            // part, which a wireless terminal does not have: the guard that kept asking the part from
            // crashing also left that terminal alone in sending its blanks straight to storage.
            if (this.patternSlotIN != null && AEApi.instance().definitions().materials().blankPattern().isSameAs(itemStack)) {
                clickSlot.putStack(this.patternSlotIN.getItemHandler().insertItem(this.patternSlotIN.getSlotIndex(), itemStack, false));
            }
        }
        return super.transferStackInSlot(p, idx);
    }

    /**
     * The blank slot is where a pattern goes to be undone: an encoded one dropped here gives its recipe
     * back to the grid and stays behind as the blank it was made from.
     */
    @Override
    public ItemStack slotClick(final int slotId, final int dragType, final ClickType clickType, final EntityPlayer player) {
        if (Platform.isServer() && clickType == ClickType.PICKUP && slotId >= 0 && slotId < this.inventorySlots.size()
                && this.inventorySlots.get(slotId) == this.patternSlotIN && this.verifyHost()
                && this.unencode(player, dragType != 1)) {
            return ItemStack.EMPTY;
        }
        return super.slotClick(slotId, dragType, clickType, player);
    }

    /**
     * Trades encoded patterns off the cursor for blank ones in the slot - the whole stack on a left click,
     * one on a right click, as any other slot would. False means the click was something else entirely, or
     * the blanks had nowhere to land; either way the caller should let the normal slot rules have it.
     */
    private boolean unencode(final EntityPlayer player, final boolean wholeStack) {
        final ItemStack held = player.inventory.getItemStack();

        if (PatternEncodingModes.forPattern(held) == null) {
            return false;
        }

        final Optional<ItemStack> maybeBlank = AEApi.instance().definitions().materials().blankPattern().maybeStack(1);
        if (!maybeBlank.isPresent()) {
            return false;
        }

        final ItemStack blank = maybeBlank.get();
        final ItemStack inSlot = this.patternSlotIN.getStack();

        if (!inSlot.isEmpty() && !Platform.itemComparisons().isSameItem(inSlot, blank)) {
            return false;
        }

        final int room = Math.min(this.patternSlotIN.getSlotStackLimit(), blank.getMaxStackSize()) - inSlot.getCount();
        final int wanted = wholeStack ? held.getCount() : 1;
        final int toSlot = Math.max(0, Math.min(wanted, room));
        // Whatever the slot cannot hold goes where blank patterns live anyway, so undoing a whole stack of
        // them is no longer capped at what one slot fits.
        final int toNetwork = (int) this.storeBlankPatterns(wanted - toSlot);
        final int traded = toSlot + toNetwork;

        if (traded <= 0) {
            return false;
        }

        // A stack is one item and one tag, so all of them carry the same recipe - read it once.
        this.loadPattern(held);

        held.shrink(traded);
        player.inventory.setItemStack(held.isEmpty() ? ItemStack.EMPTY : held);

        if (toSlot > 0) {
            blank.setCount(inSlot.getCount() + toSlot);
            this.patternSlotIN.putStack(blank);
        }

        if (player instanceof EntityPlayerMP) {
            this.updateHeld((EntityPlayerMP) player);
        }
        this.resendSlots();
        return true;
    }

    /**
     * Spreads a pattern back over the terminal, in the mode that encoded it.
     *
     * @return false for a pattern no mode can read, leaving the terminal as it was.
     */
    protected boolean loadPattern(final ItemStack pattern) {
        final PatternEncodingMode mode = PatternEncodingModes.forPattern(pattern);
        if (mode == null || !mode.load(this, pattern)) {
            return false;
        }

        this.setEncodingMode(mode.getId());
        this.markPatternLoaded();
        this.getAndUpdateOutput();
        return true;
    }

    /**
     * Records that the grid was filled in one go rather than slot by slot; see
     * {@link AbstractPartEncoder#getPatternLoads()}. The part keeps the count when there is one, because
     * {@link #detectAndSendChanges()} mirrors it back over this field every tick and would otherwise undo
     * the bump.
     */
    public void markPatternLoaded() {
        if (this.getPart() != null) {
            this.getPart().markPatternLoaded();
        } else {
            this.patternLoads++;
        }
    }

    public AbstractPartEncoder getPart() {
        return this.patternTerminal;
    }

    @Override
    public abstract boolean isSlotEnabled(int idx);

    @Override
    public IItemHandler getInventoryByName(String name) {
        if (name.equals("player")) {
            return this.getPlayerIngredientInventory();
        }
        if (this.getPart() != null) {
            return this.getPart().getInventoryByName(name);
        }
        return null;
    }

    @Override
    public boolean useRealItems() {
        return false;
    }

    @Override
    public void saveChanges() {

    }

    @Override
    public void onChangeInventory(IItemHandler inv, int slot, InvOperation mc, ItemStack removedStack, ItemStack newStack) {
        if (inv == this.crafting) {
            this.fixCraftingRecipes();
        }
    }

    void fixCraftingRecipes() {
        if (this.isCraftingMode()) {
            for (int x = 0; x < this.crafting.getSlots(); x++) {
                final ItemStack is = this.crafting.getStackInSlot(x);
                if (!is.isEmpty()) {
                    is.setCount(1);
                }
            }
        }
    }

    @Override
    public void putStackInSlot(int slotID, ItemStack stack) {
        super.putStackInSlot(slotID, stack);

        if (this.isCraftingMode() && this.isCraftingMatrixSlot(slotID)) {
            this.outputDirty = true;
        }
    }

    private boolean isCraftingMatrixSlot(final int slotID) {
        if (slotID < 0 || slotID >= this.inventorySlots.size()) {
            return false;
        }

        final Slot slot = this.inventorySlots.get(slotID);

        for (final SlotFakeCraftingMatrix matrixSlot : this.craftingSlots) {
            if (matrixSlot == slot) {
                return true;
            }
        }

        return false;
    }

    /** Called once per frame by the screen, so a burst of slot updates costs one recipe lookup, not one each. */
    public void refreshOutputIfDirty() {
        if (this.outputDirty) {
            this.outputDirty = false;
            this.getAndUpdateOutput();
        }
    }

    /**
     * Hides every slot that does not belong to the mode on screen. Where each of the rest goes, and which of
     * them a panel is showing, is the panel's own business.
     */
    public void updateSlotVisibility() {
        final ResourceLocation active = this.getEncodingMode();
        final boolean crafting = PatternEncodingModes.CRAFTING.equals(active);
        final boolean processing = PatternEncodingModes.PROCESSING.equals(active);

        if (this.craftSlot != null) {
            this.craftSlot.setHidden(!crafting);
        }

        for (final SlotFakeCraftingMatrix slot : this.craftingSlots) {
            slot.setHidden(!crafting);
        }

        for (final SlotFakeProcessingGrid slot : this.processingSlots) {
            slot.setHidden(!processing);
        }

        for (final OptionalSlotFake slot : this.outputSlots) {
            slot.setHidden(!processing);
        }

        for (final Map.Entry<ResourceLocation, Map<String, List<Slot>>> mode : this.modeSlots.entrySet()) {
            for (final List<Slot> grid : mode.getValue().values()) {
                for (final Slot slot : grid) {
                    ((AppEngSlot) slot).setHidden(!mode.getKey().equals(active));
                }
            }
        }
    }

    /**
     * Adds a ghost slot for every slot of every addon mode's grids. They go in at the origin, hidden; the mode's
     * screen places them. Called by each terminal once its own slots are in, so the slot numbers match on both
     * sides.
     * <p>
     * The modes go in by id, not in the order they were registered, which the client and the server need not
     * share.
     */
    protected void addModeSlots() {
        final List<PatternEncodingMode> modes = new ArrayList<>(PatternEncodingModes.getAll());
        modes.sort(Comparator.comparing(mode -> mode.getId().toString()));
        for (final PatternEncodingMode mode : modes) {
            if (EncoderGrids.isBuiltIn(mode.getId())) {
                continue;
            }
            final Map<String, List<Slot>> grids = new LinkedHashMap<>();
            for (final PatternGrid grid : mode.getGrids()) {
                final IItemHandler inv = this.getEncodingGrid(mode, grid.getName());
                final List<Slot> slots = new ArrayList<>();
                for (int i = 0; i < grid.getSize(); i++) {
                    final SlotFakePatternGrid slot = grid.isItemsOnly()
                            ? new SlotFakeCraftingMatrix(inv, i, 0, 0)
                            : new SlotFakeProcessingGrid(inv, i, 0, 0);
                    slot.setHidden(true);
                    this.addSlotToContainer(slot);
                    slots.add(slot);
                }
                grids.put(grid.getName(), slots);
            }
            this.modeSlots.put(mode.getId(), grids);
        }
    }

    /** The ghost slots of one grid of the mode on screen, in slot order. */
    public List<Slot> getGridSlots(final String grid) {
        final ResourceLocation active = this.getEncodingMode();

        if (PatternEncodingModes.CRAFTING.equals(active)) {
            return CraftingEncodingMode.GRID.equals(grid) ? Arrays.asList(this.craftingSlots) : Collections.emptyList();
        }

        if (PatternEncodingModes.PROCESSING.equals(active)) {
            if (ProcessingEncodingMode.INPUTS.equals(grid)) {
                return Arrays.asList(this.processingSlots);
            }
            return ProcessingEncodingMode.OUTPUTS.equals(grid) ? Arrays.asList(this.outputSlots) : Collections.emptyList();
        }

        return this.modeSlots.getOrDefault(active, Collections.emptyMap()).getOrDefault(grid, Collections.emptyList());
    }

    /** Every slot of the mode on screen, whichever grid it belongs to. */
    private List<Slot> activeModeSlots() {
        final List<Slot> slots = new ArrayList<>();
        for (final PatternGrid grid : this.getMode().getGrids()) {
            slots.addAll(this.getGridSlots(grid.getName()));
        }
        return slots;
    }

    @Override
    public void onSlotChange(final Slot s) {
        if (s == this.patternSlotOUT && Platform.isServer()) {
            this.resendSlots();
        }
        if (s == this.craftSlot && Platform.isClient()) {
            this.outputDirty = true;
        }
    }

    /**
     * A click still in flight tells the client to ignore slot updates, and the tick's own sync marks them
     * sent all the same - so whatever we changed here never reaches the screen until the terminal is
     * reopened. Push the slots we touch by hand, then let the sync catch the rest.
     */
    private void resendSlots() {
        if (Platform.isClient()) {
            return;
        }

        for (final Slot slot : this.inventorySlots) {
            if (slot instanceof OptionalSlotFake || slot instanceof SlotFakePatternGrid
                    || slot == this.patternSlotIN || slot == this.patternSlotOUT) {
                for (final IContainerListener listener : this.listeners) {
                    listener.sendSlotContents(this, slot.slotNumber, slot.getStack());
                }
            }
        }

        for (final IContainerListener listener : this.listeners) {
            if (listener instanceof EntityPlayerMP) {
                ((EntityPlayerMP) listener).isChangingQuantityOnly = false;
            }
        }
        this.detectAndSendChanges();
    }

    public void encodeAndMoveToInventory() {
        encode();
        ItemStack output = this.patternSlotOUT.getStack();
        if (!output.isEmpty()) {
            if (!getPlayerInv().addItemStackToInventory(output)) {
                getPlayerInv().player.dropItem(output, false);
            }
            this.patternSlotOUT.putStack(ItemStack.EMPTY);
        }
    }

    public void encode() {
        final ItemStack output = this.patternSlotOUT.getStack();

        // The slot holds either nothing, which costs a blank, or a pattern to write over, which does not.
        if (!output.isEmpty() && !this.isPattern(output)) {
            return;
        }

        final ItemStack encoded = this.getMode().encode(this, this.getPlayerInv().player);
        if (encoded.isEmpty()) {
            return;
        }
        // An addon's mode writes its own tag and leaves the author out, which the tooltip reads.
        if (encoded.hasTagCompound() && !encoded.getTagCompound().hasKey("author")) {
            encoded.getTagCompound().setString("author", this.getPlayerInv().player.getName());
        }

        if (output.isEmpty()) {
            final ItemStack blanks = this.patternSlotIN.getStack();

            if (!blanks.isEmpty() && this.isPattern(blanks)) {
                blanks.setCount(blanks.getCount() - 1);
                if (blanks.getCount() == 0) {
                    this.patternSlotIN.putStack(ItemStack.EMPTY);
                }
            } else if (this.takeBlankPattern() <= 0) {
                return;
            }
        }

        this.patternSlotOUT.putStack(encoded);
    }

    /**
     * The blank pattern as a network key, or null where the feature that defines it is switched off.
     * Cached: the encoder asks per encode, its screen asks per frame.
     */
    public static AEItemKey blankPatternKey() {
        if (blankPatternKey == null) {
            blankPatternKey = AEApi.instance().definitions().materials().blankPattern().maybeStack(1)
                    .map(AEItemKey::of).orElse(null);
        }
        return blankPatternKey;
    }

    /** The slot blank patterns are spent from, which stands empty whenever the network supplies them. */
    public SlotRestrictedInput getBlankPatternSlot() {
        return this.patternSlotIN;
    }

    /** One blank pattern out of the network, for an encode with nothing in the slot to spend. */
    private long takeBlankPattern() {
        final AEItemKey blank = blankPatternKey();
        if (blank == null || this.getPowerSource() == null || this.getCellInventory() == null) {
            return 0;
        }
        return Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), blank, 1, this.getActionSource());
    }

    /** @return how many of {@code amount} the network took, which is none when it is out of reach. */
    private long storeBlankPatterns(final int amount) {
        final AEItemKey blank = blankPatternKey();
        if (amount <= 0 || blank == null || this.getPowerSource() == null || this.getCellInventory() == null) {
            return 0;
        }
        return Platform.poweredInsert(this.getPowerSource(), this.getCellInventory(), blank, amount, this.getActionSource());
    }

    public void multiply(int multiple) {
        boolean canMultiplyInputs = true;
        boolean canMultiplyOutputs = true;

        for (final SlotFakeProcessingGrid inputSlot : this.processingSlots) {
            final ItemStack in = inputSlot.getStack();
            if (!in.isEmpty() && !fits(in, amountIn(in) * multiple)) {
                canMultiplyInputs = false;
            }
        }
        for (final OptionalSlotFake outputSlot : this.outputSlots) {
            final ItemStack out = outputSlot.getStack();
            if (!out.isEmpty() && !fits(out, amountIn(out) * multiple)) {
                canMultiplyOutputs = false;
            }
        }
        if (canMultiplyInputs && canMultiplyOutputs) {
            for (final SlotFakeProcessingGrid inputSlot : this.processingSlots) {
                final ItemStack stack = inputSlot.getStack();
                if (!stack.isEmpty()) {
                    setAmount(inputSlot, stack, amountIn(stack) * multiple);
                }
            }
            for (final OptionalSlotFake outputSlot : this.outputSlots) {
                final ItemStack stack = outputSlot.getStack();
                if (!stack.isEmpty()) {
                    setAmount(outputSlot, stack, amountIn(stack) * multiple);
                }
            }
        }
    }

    public void divide(int divide) {
        boolean canDivideInputs = true;
        boolean canDivideOutputs = true;

        for (final SlotFakeProcessingGrid inputSlot : this.processingSlots) {
            final ItemStack in = inputSlot.getStack();
            if (!in.isEmpty() && amountIn(in) % divide != 0) {
                canDivideInputs = false;
            }
        }
        for (final OptionalSlotFake outputSlot : this.outputSlots) {
            final ItemStack out = outputSlot.getStack();
            if (!out.isEmpty() && amountIn(out) % divide != 0) {
                canDivideOutputs = false;
            }
        }
        if (canDivideInputs && canDivideOutputs) {
            for (final SlotFakeProcessingGrid inputSlot : this.processingSlots) {
                final ItemStack stack = inputSlot.getStack();
                if (!stack.isEmpty()) {
                    setAmount(inputSlot, stack, amountIn(stack) / divide);
                }
            }
            for (final OptionalSlotFake outputSlot : this.outputSlots) {
                final ItemStack stack = outputSlot.getStack();
                if (!stack.isEmpty()) {
                    setAmount(outputSlot, stack, amountIn(stack) / divide);
                }
            }
        }
    }

    public void increase(int increase) {
        boolean canIncreaseInputs = true;
        boolean canIncreaseOutputs = true;

        for (final SlotFakeProcessingGrid inputSlot : this.processingSlots) {
            final ItemStack in = inputSlot.getStack();
            if (!in.isEmpty() && !fits(in, amountIn(in) + stepAmount(in, increase))) {
                canIncreaseInputs = false;
            }
        }
        for (final OptionalSlotFake outputSlot : this.outputSlots) {
            final ItemStack out = outputSlot.getStack();
            if (!out.isEmpty() && !fits(out, amountIn(out) + stepAmount(out, increase))) {
                canIncreaseOutputs = false;
            }
        }
        if (canIncreaseInputs && canIncreaseOutputs) {
            for (final SlotFakeProcessingGrid inputSlot : this.processingSlots) {
                final ItemStack stack = inputSlot.getStack();
                if (!stack.isEmpty()) {
                    setAmount(inputSlot, stack, amountIn(stack) + stepAmount(stack, increase));
                }
            }
            for (final OptionalSlotFake outputSlot : this.outputSlots) {
                final ItemStack stack = outputSlot.getStack();
                if (!stack.isEmpty()) {
                    setAmount(outputSlot, stack, amountIn(stack) + stepAmount(stack, increase));
                }
            }
        }
    }

    public void decrease(int decrease) {
        boolean canDecreaseInputs = true;
        boolean canDecreaseOutputs = true;

        for (final SlotFakeProcessingGrid inputSlot : this.processingSlots) {
            final ItemStack in = inputSlot.getStack();
            if (!in.isEmpty() && amountIn(in) - stepAmount(in, decrease) < 1) {
                canDecreaseInputs = false;
            }
        }
        for (final OptionalSlotFake outputSlot : this.outputSlots) {
            final ItemStack out = outputSlot.getStack();
            if (!out.isEmpty() && amountIn(out) - stepAmount(out, decrease) < 1) {
                canDecreaseOutputs = false;
            }
        }
        if (canDecreaseInputs && canDecreaseOutputs) {
            for (final SlotFakeProcessingGrid inputSlot : this.processingSlots) {
                final ItemStack stack = inputSlot.getStack();
                if (!stack.isEmpty()) {
                    setAmount(inputSlot, stack, amountIn(stack) - stepAmount(stack, decrease));
                }
            }
            for (final OptionalSlotFake outputSlot : this.outputSlots) {
                final ItemStack stack = outputSlot.getStack();
                if (!stack.isEmpty()) {
                    setAmount(outputSlot, stack, amountIn(stack) - stepAmount(stack, decrease));
                }
            }
        }
    }

    /**
     * The count these multiply/divide/+1/-1 buttons actually work on: a wrapped key's amount lives in its
     * NBT, not in {@link ItemStack#getCount()}, which is always exactly one for a placeholder.
     */
    private static long amountIn(final ItemStack stack) {
        final GenericStack wrapped = GenericStack.unwrapItemStack(stack);
        return wrapped == null ? stack.getCount() : wrapped.amount();
    }

    /** Whether a slot can hold the amount a button would give it: an ordinary item counts in an int. */
    private static boolean fits(final ItemStack stack, final long amount) {
        return amount >= 1 && (amount <= Integer.MAX_VALUE || GenericStack.unwrapItemStack(stack) != null);
    }

    /**
     * The +1/-1 buttons step by one of the key's own unit - a bucket per press for a fluid, the same
     * convention {@link appeng.container.AEBaseContainer#adjustAmount} uses for scrolling, since a
     * millibucket per press would take a thousand presses to fill one.
     */
    private static long stepAmount(final ItemStack stack, final int steps) {
        final GenericStack wrapped = GenericStack.unwrapItemStack(stack);
        final long unit = wrapped == null ? 1 : Math.max(1, wrapped.what().getAmountPerUnit());
        return (long) steps * unit;
    }

    /**
     * Writes a new amount back the way the slot can actually hold it - a plain count for an ordinary item,
     * or a freshly wrapped placeholder for a key whose amount cannot live in {@link ItemStack#getCount()}.
     */
    private static void setAmount(final Slot slot, final ItemStack stack, final long amount) {
        final GenericStack wrapped = GenericStack.unwrapItemStack(stack);
        if (wrapped == null) {
            // Through the slot, so the inventory hears of it and the terminal (or the wireless one's item) saves.
            final ItemStack changed = stack.copy();
            changed.setCount((int) Math.min(Integer.MAX_VALUE, amount));
            slot.putStack(changed);
        } else {
            slot.putStack(GenericStack.wrapInItemStack(wrapped.what(), amount));
        }
    }

    protected ItemStack getAndUpdateOutput() {
        final World world = this.getPlayerInv().player.world;
        // Not this container: every setInventorySlotContents below would then fire onCraftMatrixChanged,
        // and each of those is a full detectAndSendChanges.
        final InventoryCrafting ic = new InventoryCrafting(new ContainerNull(), 3, 3);

        for (int x = 0; x < ic.getSizeInventory(); x++) {
            ic.setInventorySlotContents(x, this.crafting.getStackInSlot(x));
        }

        if (this.currentRecipe == null || !this.currentRecipe.matches(ic, world)) {
            this.currentRecipe = CraftingManager.findMatchingRecipe(ic, world);
        }

        final ItemStack is;

        if (this.currentRecipe == null) {
            is = ItemStack.EMPTY;
        } else {
            is = this.currentRecipe.getCraftingResult(ic);
        }

        this.cOut.setStackInSlot(0, is);
        return is;
    }

    public boolean isCraftingMode() {
        return PatternEncodingModes.CRAFTING.toString().equals(this.encodingMode);
    }

    public ResourceLocation getEncodingMode() {
        return this.getMode().getId();
    }

    public PatternEncodingMode getMode() {
        return PatternEncodingModes.getOrDefault(new ResourceLocation(this.encodingMode));
    }

    public void setEncodingMode(final ResourceLocation mode) {
        this.encodingMode = PatternEncodingModes.getOrDefault(mode).getId().toString();
        if (getPart() != null) {
            getPart().setEncodingMode(mode);
        } else if (iGuiItemObject != null) {
            final NBTTagCompound tag = iGuiItemObject.getItemStack().getTagCompound();
            if (tag != null) {
                tag.setString("encodingMode", this.encodingMode);
                tag.removeTag("isCraftingMode");
            }
        }
        this.updateSlotVisibility();
    }

    /**
     * The mode the player picked. Carries the grid over between crafting and processing, which plain
     * {@link #setEncodingMode} must not do: that one also runs when the container is only catching up with the
     * mode its terminal was already in, and would mirror a stale grid over a saved one.
     */
    public void switchEncodingMode(final ResourceLocation mode) {
        final ResourceLocation from = this.getEncodingMode();

        this.setEncodingMode(mode);

        final ResourceLocation to = this.getEncodingMode();
        if (PatternEncodingModes.CRAFTING.equals(to) && PatternEncodingModes.PROCESSING.equals(from)) {
            this.copyToMatrix();
            this.fixCraftingRecipes();
        } else if (PatternEncodingModes.PROCESSING.equals(to) && PatternEncodingModes.CRAFTING.equals(from)) {
            this.copyToProcessing();
        }
    }

    @Override
    public IItemHandler getEncodingGrid(final PatternEncodingMode mode, final String grid) {
        if (getPart() != null) {
            return getPart().getEncodingGrid(mode, grid);
        }
        if (PatternEncodingModes.CRAFTING.equals(mode.getId())) {
            return CraftingEncodingMode.GRID.equals(grid) ? this.crafting : null;
        }
        if (PatternEncodingModes.PROCESSING.equals(mode.getId())) {
            return ProcessingEncodingMode.OUTPUTS.equals(grid) ? this.getInventoryByName("output")
                    : ProcessingEncodingMode.INPUTS.equals(grid) ? this.processing : null;
        }
        return this.modeGrids == null ? null : this.modeGrids.get(mode.getId(), grid);
    }

    @Override
    public World getEncodingWorld() {
        return this.getPlayerInv().player.world;
    }

    @Override
    public boolean isSubstitution() {
        return this.substitute;
    }

    @Override
    public void setSubstitution(final boolean substitute) {
        this.setSubstitute(substitute);
    }

    @Override
    public boolean isFluidSubstitution() {
        return this.substituteFluids;
    }

    @Override
    public void setFluidSubstitution(final boolean substitute) {
        this.setSubstituteFluids(substitute);
    }

    /**
     * Carries the processing grid over into the crafting matrix, so a recipe typed in one mode does not
     * have to be typed again in the other. Only what a crafting recipe can hold survives: one of each, and
     * nothing that is not an item.
     */
    private void copyToMatrix() {
        if (this.processing == null || this.crafting == null) {
            return;
        }

        for (int i = 0; i < this.crafting.getSlots() && i < this.processing.getSlots(); i++) {
            final ItemStack stack = this.processing.getStackInSlot(i);

            if (GenericStack.unwrapItemStack(stack) != null) {
                // Left where it is. The matrix has no way to show a fluid, so clearing it here would be
                // this screen throwing away something the player never saw and never asked to remove.
                ItemHandlerUtil.setStackInSlot(this.crafting, i, ItemStack.EMPTY);
            } else {
                final ItemStack one = stack.copy();
                if (!one.isEmpty()) {
                    one.setCount(1);
                }
                ItemHandlerUtil.setStackInSlot(this.crafting, i, one);
            }
        }

        this.getAndUpdateOutput();
    }

    /**
     * The way back. A copy never overwrites what the side it came from could not hold, so the matrix
     * speaks only for the nine squares it has and only for items: a count already typed in processing
     * mode survives the trip, and so does a fluid the matrix was never able to show.
     */
    private void copyToProcessing() {
        if (this.processing == null || this.crafting == null) {
            return;
        }

        for (int i = 0; i < this.crafting.getSlots() && i < this.processing.getSlots(); i++) {
            final ItemStack matrix = this.crafting.getStackInSlot(i);
            final ItemStack current = this.processing.getStackInSlot(i);

            if (matrix.isEmpty()) {
                if (!current.isEmpty() && GenericStack.unwrapItemStack(current) == null) {
                    ItemHandlerUtil.setStackInSlot(this.processing, i, ItemStack.EMPTY);
                }
            } else if (!Platform.itemComparisons().isSameItem(matrix, current)) {
                final ItemStack one = matrix.copy();
                one.setCount(1);
                ItemHandlerUtil.setStackInSlot(this.processing, i, one);
            }
        }
    }

    @Override
    public boolean isInverted() {
        return this.inverted;
    }

    @Override
    public void setInverted(final boolean inverted) {
        this.inverted = inverted;
        if (getPart() != null) {
            getPart().setInverted(inverted);
        } else {
            PatternHelper.clearUnreachable(this.processing, this.getInventoryByName("output"), inverted);
            if (iGuiItemObject != null) {
                final NBTTagCompound tag = iGuiItemObject.getItemStack().getTagCompound();
                if (tag != null) {
                    tag.setBoolean("isInverted", inverted);
                }
            }
        }
        this.updateSlotVisibility();
    }

    boolean isSubstitute() {
        return this.substitute;
    }

    public void setSubstitute(final boolean substitute) {
        this.substitute = substitute;
        if (getPart() != null) {
            getPart().setSubstitution(substitute);
        } else if (iGuiItemObject != null) {
            NBTTagCompound nbtTagCompound = iGuiItemObject.getItemStack().getTagCompound();
            if (nbtTagCompound != null) {
                nbtTagCompound.setBoolean("isSubstitute", substitute);
            }
        }
    }

    boolean isSubstituteFluids() {
        return this.substituteFluids;
    }

    public void setSubstituteFluids(final boolean substituteFluids) {
        this.substituteFluids = substituteFluids;
        if (getPart() != null) {
            getPart().setFluidSubstitution(substituteFluids);
        } else if (iGuiItemObject != null) {
            NBTTagCompound nbtTagCompound = iGuiItemObject.getItemStack().getTagCompound();
            if (nbtTagCompound != null) {
                nbtTagCompound.setBoolean("isSubstituteFluids", substituteFluids);
            }
        }
    }

    /**
     * The catch-up runs before the sync, not after: the first sync goes out as the terminal opens, and a
     * field still holding its default there means the screen draws the wrong mode until the next tick.
     */
    @Override
    public void detectAndSendChanges() {
        this.readHostState();
        super.detectAndSendChanges();
    }

    private void readHostState() {
        if (Platform.isServer()) {
            this.canUndoUpload = PatternUpload.canReturn(this.getPlayerInv().player);

            if (getPart() != null) {
                if (!this.getEncodingMode().equals(this.getPart().getEncodingMode())) {
                    this.setEncodingMode(this.getPart().getEncodingMode());
                }
                this.substitute = this.getPart().isSubstitution();
                this.substituteFluids = this.getPart().isFluidSubstitution();
                this.inverted = this.getPart().isInverted();
                this.patternLoads = this.getPart().getPatternLoads();
            } else if (iGuiItemObject != null) {
                NBTTagCompound nbtTagCompound = iGuiItemObject.getItemStack().getTagCompound();
                if (nbtTagCompound != null) {
                    final ResourceLocation saved = savedMode(nbtTagCompound);
                    if (!this.getEncodingMode().equals(saved)) {
                        this.setEncodingMode(saved);
                    }
                } else {
                    nbtTagCompound = new NBTTagCompound();
                    nbtTagCompound.setString("encodingMode", PatternEncodingModes.PROCESSING.toString());
                    iGuiItemObject.getItemStack().setTagCompound(nbtTagCompound);
                }
                nbtTagCompound = iGuiItemObject.getItemStack().getTagCompound();
                if (nbtTagCompound != null) {
                    if (nbtTagCompound.hasKey("isSubstitute")) {
                        boolean substitute = nbtTagCompound.getBoolean("isSubstitute");
                        if (this.isSubstitute() != substitute) {
                            this.setSubstitute(substitute);
                        }
                    } else {
                        nbtTagCompound.setBoolean("isSubstitute", false);
                    }

                    if (nbtTagCompound.hasKey("isSubstituteFluids")) {
                        boolean substituteFluids = nbtTagCompound.getBoolean("isSubstituteFluids");
                        if (this.isSubstituteFluids() != substituteFluids) {
                            this.setSubstituteFluids(substituteFluids);
                        }
                    } else {
                        nbtTagCompound.setBoolean("isSubstituteFluids", false);
                    }

                    if (nbtTagCompound.hasKey("isInverted")) {
                        this.inverted = nbtTagCompound.getBoolean("isInverted");
                    } else {
                        nbtTagCompound.setBoolean("isInverted", false);
                    }
                } else {
                    nbtTagCompound = new NBTTagCompound();
                    nbtTagCompound.setBoolean("isSubstitute", false);
                    iGuiItemObject.getItemStack().setTagCompound(nbtTagCompound);
                }
            }
        }
    }

    /**
     * The mode a wireless terminal was left in. One saved before there were modes says only whether it was
     * crafting, and one never opened says nothing, which has always meant processing.
     */
    public static ResourceLocation savedMode(final NBTTagCompound tag) {
        if (tag.hasKey("encodingMode")) {
            return PatternEncodingModes.getOrDefault(new ResourceLocation(tag.getString("encodingMode"))).getId();
        }
        return tag.getBoolean("isCraftingMode") ? PatternEncodingModes.CRAFTING : PatternEncodingModes.PROCESSING;
    }

    @Override
    public void onUpdate(final String field, final Object oldValue, final Object newValue) {
        super.onUpdate(field, oldValue, newValue);

        if (field.equals("encodingMode")) {
            this.getAndUpdateOutput();
            this.updateSlotVisibility();
        }

        if (field.equals("inverted")) {
            this.updateSlotVisibility();
        }
    }

    /** A blank, or a pattern some mode can write over. */
    boolean isPattern(final ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return AEApi.instance().definitions().materials().blankPattern().isSameAs(stack)
                || PatternEncodingModes.forPattern(stack) != null;
    }

    public void clear() {
        for (final Slot s : this.craftingSlots) {
            s.putStack(ItemStack.EMPTY);
        }

        for (final Slot s : this.processingSlots) {
            s.putStack(ItemStack.EMPTY);
        }

        for (final Slot s : this.outputSlots) {
            s.putStack(ItemStack.EMPTY);
        }

        for (final Slot s : this.activeModeSlots()) {
            s.putStack(ItemStack.EMPTY);
        }

        this.detectAndSendChanges();
        this.getAndUpdateOutput();
    }

    public void craftOrGetItem(final PacketPatternSlot packetPatternSlot) {
        if (packetPatternSlot.slotItem != null && this.getCellInventory() != null) {
            final AEKey outKey = packetPatternSlot.slotItem.what();
            final long outAmount = packetPatternSlot.slotItem.amount();

            // The crafting-preview grid is a vanilla 3x3 matrix, so only ever holds real ItemStacks.
            if (!(outKey instanceof AEItemKey)) {
                return;
            }

            InventoryAdaptor inv = new AdaptorItemHandler(new WrapperCursorItemHandler(this.getPlayerInv().player.inventory));
            final InventoryAdaptor playerInv = InventoryAdaptor.getAdaptor(this.getPlayerInv().player);

            if (packetPatternSlot.shift) {
                inv = playerInv;
            }

            if (!inv.simulateAdd(GenericStack.wrapInItemStack(outKey, outAmount)).isEmpty()) {
                return;
            }

            final long extracted = Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), outKey, outAmount, this.getActionSource());
            final EntityPlayer p = this.getPlayerInv().player;

            if (extracted > 0) {
                inv.addItems(GenericStack.wrapInItemStack(outKey, extracted));
                if (p instanceof EntityPlayerMP) {
                    this.updateHeld((EntityPlayerMP) p);
                }
                this.detectAndSendChanges();
                return;
            }

            final InventoryCrafting ic = new InventoryCrafting(new ContainerNull(), 3, 3);
            final InventoryCrafting real = new InventoryCrafting(new ContainerNull(), 3, 3);

            for (int x = 0; x < 9; x++) {
                ic.setInventorySlotContents(x, GenericStack.wrapInItemStack(packetPatternSlot.pattern[x]));
            }

            final IRecipe r = CraftingManager.findMatchingRecipe(ic, p.world);

            if (r == null) {
                return;
            }

            MEStorage storage = null;
            if (getPart() != null) {
                storage = this.getPart().getInventory();
            } else if (iGuiItemObject != null) {
                storage = ((ITerminalHost) iGuiItemObject).getInventory();
            }

            final KeyCounter all = storage.getAvailableStacks();

            final ItemStack is = r.getCraftingResult(ic);

            for (int x = 0; x < ic.getSizeInventory(); x++) {
                if (!ic.getStackInSlot(x).isEmpty()) {
                    final ItemStack pulled = Platform.extractItemsByRecipe(this.getPowerSource(), this.getActionSource(), storage, p.world, r, is, ic,
                            ic.getStackInSlot(x), x, all, Actionable.MODULATE, ItemViewCell.createFilter(this.getViewCells()));
                    real.setInventorySlotContents(x, pulled);
                }
            }

            final IRecipe rr = CraftingManager.findMatchingRecipe(real, p.world);

            if (rr == r && Platform.itemComparisons().isSameItem(rr.getCraftingResult(real), is)) {
                final InventoryCraftResult craftingResult = new InventoryCraftResult();
                craftingResult.setRecipeUsed(rr);

                final SlotCrafting sc = new SlotCrafting(p, real, craftingResult, 0, 0, 0);
                sc.onTake(p, is);

                for (int x = 0; x < real.getSizeInventory(); x++) {
                    final ItemStack failed = playerInv.addItems(real.getStackInSlot(x));

                    if (!failed.isEmpty()) {
                        p.dropItem(failed, false);
                    }
                }

                inv.addItems(is);
                if (p instanceof EntityPlayerMP) {
                    this.updateHeld((EntityPlayerMP) p);
                }
                this.detectAndSendChanges();
            } else {
                for (int x = 0; x < real.getSizeInventory(); x++) {
                    final ItemStack failed = real.getStackInSlot(x);
                    if (!failed.isEmpty()) {
                        final AEItemKey what = AEItemKey.of(failed);
                        final long returned = what == null ? 0 : this.getCellInventory()
                                .insert(what, failed.getCount(), Actionable.MODULATE,
                                        new MachineSource(this.getPart() != null ? this.getPart() : (IActionHost) iGuiItemObject));
                        // What the network gives out it need not take back: a read-only bus, a full cell.
                        if (returned < failed.getCount()) {
                            final ItemStack rest = failed.copy();
                            rest.shrink((int) returned);
                            final ItemStack noRoom = playerInv.addItems(rest);
                            if (!noRoom.isEmpty()) {
                                p.dropItem(noRoom, false);
                            }
                        }
                    }
                }
            }
        }
    }
    @Nullable
    @Override
    public PatternMultiplierHost getPatternMultiplier() {
        return this.patternMultiplier;
    }
}
