/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2013 - 2015, AlgorithmX2, All rights reserved.
 *
 * Applied Energistics 2 is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Applied Energistics 2 is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Applied Energistics 2.  If not, see <http://www.gnu.org/licenses/lgpl>.
 */

package appeng.client.gui;


import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.behaviors.ContainerItemStrategy;
import appeng.api.config.Actionable;
import appeng.api.integrations.hei.IngredientConverters;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.widgets.GuiCustomSlot;
import appeng.client.gui.widgets.GuiScrollbar;
import appeng.client.gui.widgets.ITooltip;
import appeng.client.gui.widgets.MEGuiTextField;
import appeng.client.me.InternalSlotME;
import appeng.client.me.SlotDisconnected;
import appeng.container.implementations.ContainerInterfaceConfigurationTerminal;
import appeng.client.me.SlotME;
import appeng.client.render.StackSizeRenderer;
import appeng.container.AEBaseContainer;
import appeng.container.implementations.ContainerInterface;
import appeng.container.implementations.ContainerPatternEncoder;
import appeng.container.me.GridInventoryEntry;
import appeng.container.slot.*;
import appeng.container.slot.AppEngSlot.hasCalculatedValidness;
import appeng.core.AELog;
import appeng.core.AppEng;
import appeng.core.localization.ButtonToolTips;
import appeng.core.localization.Tooltips;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.PacketInventoryAction;
import appeng.core.sync.packets.PacketSwapSlots;
import appeng.helpers.InventoryAction;
import appeng.integration.Integrations;
import appeng.util.Platform;
import appeng.api.config.Settings;
import appeng.client.gui.widgets.GuiImgButton;
import appeng.core.AEClientConfig;
import com.google.common.base.Joiner;
import com.google.common.base.Stopwatch;
import com.google.common.collect.Lists;
import mezz.jei.api.gui.IGhostIngredientHandler;
import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.Optional;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import yalter.mousetweaks.api.IMTModGuiContainer2;

import java.awt.*;
import java.io.IOException;
import java.util.List;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static appeng.integration.modules.jei.JEIPlugin.aeGuiHandler;
import static appeng.integration.modules.jei.JEIPlugin.runtime;

@Optional.Interface(iface = "yalter.mousetweaks.api.IMTModGuiContainer2", modid = "mousetweaks")
public abstract class AEBaseGui extends GuiContainer implements IMTModGuiContainer2 {
    private final List<InternalSlotME> meSlots = new ArrayList<>();
    // drag y
    private final Set<Slot> drag_click = new HashSet<>();
    /**
     * The remote slots a drag has passed over, by interface id and index: the terminals that show them build new
     * slot objects every frame, so the objects themselves never repeat.
     */
    private final Set<Map.Entry<Long, Integer>> dragRemote = new HashSet<>();
    @Nullable
    private SlotDisconnected dragFirstRemote;
    private boolean ignoreGhostDropClick;

    /**
     * What HEI is dragging as a ghost right now, or empty. One drag at a time, one screen at a time, and
     * only ever the client's - so the whole game has room for exactly one of these.
     */
    private static ItemStack ghostDragged = ItemStack.EMPTY;
    protected final StackSizeRenderer stackSizeRenderer = new StackSizeRenderer();

    /**
     * What a button standing outside a window leaves between itself and the window's edge. The columns down
     * the left at {@code guiLeft - 18} are these same two pixels, counted from the far side of a 16 wide
     * button.
     */
    protected static final int BUTTON_GAP = 2;

    /** The panel sheet, and the square of it each corner takes. */
    private static final ResourceLocation PANEL = new ResourceLocation(AppEng.MOD_ID, "textures/guis/panel.png");
    private static final int PANEL_TEXTURE = 64;
    /** How deep a panel's own frame is, which is what a second panel must overlap to hide a shared edge. */
    public static final int PANEL_CORNER = 8;
    /** How much of that is the frame itself: the last three rows of an edge, the five before it are fill. */
    private static final int PANEL_FRAME = 3;
    /** The panel's own two frame colours and its fill, for the one corner the sheet has no piece for. */
    private static final int PANEL_FILL_COLOR = 0xFFC6C6C6;
    private static final int PANEL_OUTLINE_COLOR = 0xFF000000;

    /** Which sides of a panel wear its frame; a side left out runs on as fill. See {@link #drawPanel}. */
    public static final int PANEL_EDGE_TOP = 1;
    public static final int PANEL_EDGE_BOTTOM = 2;
    public static final int PANEL_EDGE_LEFT = 4;
    public static final int PANEL_EDGE_RIGHT = 8;
    public static final int PANEL_EDGE_ALL =
            PANEL_EDGE_TOP | PANEL_EDGE_BOTTOM | PANEL_EDGE_LEFT | PANEL_EDGE_RIGHT;
    protected static final int PANEL_LIGHT_COLOR = 0xFFFFFFFF;
    protected static final int PANEL_SHADOW_COLOR = 0xFF555555;
    /** The shadow a sunken well casts on its top and left, for a screen painting a recess of its own. */
    protected static final int SLOT_SHADOW_COLOR = 0xFF373737;
    /** The grey every arrow in the mod's windows is drawn in. */
    private static final int ARROW_COLOR = 0xFF8B8B8B;
    private static final int SLOT_FILL_COLOR = 0xFF8B8B8B;
    private GuiScrollbar myScrollBar = null;
    private boolean disableShiftClick = false;
    private Stopwatch dbl_clickTimer = Stopwatch.createStarted();
    private ItemStack dbl_whichItem = ItemStack.EMPTY;
    private Slot bl_clicked;
    private boolean haltDragging = false;
    private boolean handlingMouse = false;
    private boolean layoutDirty = false;

    public List<GuiCustomSlot> getGuiSlots() {
        return guiSlots;
    }

    protected final List<GuiCustomSlot> guiSlots = new ArrayList<>();

    public AEBaseGui(final Container container) {
        super(container);
        if (container instanceof AEBaseContainer) {
            ((AEBaseContainer) container).setScreen(this);
        }
    }

    /**
     * The screen of the window the server has open, which is where its updates belong: not always the one shown,
     * as HEI's recipes or a pattern's view may stand over it.
     */
    @Nullable
    public static GuiScreen ofOpenContainer(final EntityPlayer player) {
        final GuiScreen screen = player.openContainer instanceof AEBaseContainer
                ? ((AEBaseContainer) player.openContainer).getScreen()
                : null;
        return screen != null ? screen : Minecraft.getMinecraft().currentScreen;
    }

    protected static String join(final Collection<String> toolTip, final String delimiter) {
        final Joiner joiner = Joiner.on(delimiter);

        return joiner.join(toolTip);
    }

    @Override
    public void initGui() {
        super.initGui();

        // Nothing can still be mid-drag on a screen that is only now being laid out
        ghostDragEnded();

        // Held keys repeat on every screen of the mod's, rather than on the ones that remembered to ask.
        // A screen without a text field is unaffected: nothing it reads in keyTyped cares about repeats.
        Keyboard.enableRepeatEvents(true);

        final List<Slot> slots = this.getInventorySlots();
        final Iterator<Slot> i = slots.iterator();
        while (i.hasNext()) {
            if (i.next() instanceof SlotME) {
                i.remove();
            }
        }

        for (final InternalSlotME me : this.meSlots) {
            slots.add(me.createSlot());
        }
    }

    /**
     * Whether a text field on this screen currently has the keyboard.
     * <p>
     * Anything that reads a raw key press before the screen does has to ask this first, or typing a letter
     * into a search box triggers whatever that letter is bound to. HEI's own handler makes the same check
     * for its own field; a screen with a field of ours has to answer for it.
     */
    public boolean isTextFieldFocused() {
        return false;
    }

    /**
     * Whether {@code what} is craftable through this screen's own network view, for the small "+" marker
     * on a fake slot that merely displays a key rather than stocking it - a pattern's crafting grid or
     * output. Overridden where a repo exists to ask; every other screen has none and stays uncraftable.
     */
    public boolean isDisplayedKeyCraftable(final AEKey what) {
        return false;
    }

    /**
     * Whether {@code what} is craftable only through a medium that keeps its results, so the mark is drawn
     * in the colour that says the craft delivers nothing. Only ever asked about a key already craftable.
     */
    public boolean isDisplayedKeyFakeCraftable(final AEKey what) {
        return false;
    }

    /**
     * Whether a middle click on this fake slot should open the amount screen, which is only where a
     * configured amount means something. A filter slot matches on the key alone, and a crafting-mode pattern
     * slot is one item of the recipe, so neither has an amount to set.
     */
    /**
     * Whether the machine is currently set to ignore what is in this slot, which is drawn over the way an
     * unpowered slot is - the slot keeps what it holds, and means nothing while this is true.
     */
    protected boolean isSlotIgnored(final Slot slot) {
        return false;
    }

    /**
     * The search boxes on this screen a key's name can be put into, in screen coordinates. Empty unless the
     * screen has one; see {@link KeySearchTarget}.
     */
    public List<KeySearchTarget> getKeySearchTargets() {
        return Collections.emptyList();
    }

    /**
     * Clicking a search box with something on the cursor searches for it, the same as dragging it there out
     * of HEI. The item is not put down and not taken: the click only reads what is being carried.
     */
    private boolean searchForCarried(final int mouseX, final int mouseY) {
        final List<KeySearchTarget> targets = this.getKeySearchTargets();
        if (targets.isEmpty()) {
            return false;
        }

        final GenericStack carried = GenericStack.resolveItemStack(this.mc.player.inventory.getItemStack());
        if (carried == null) {
            return false;
        }

        for (final KeySearchTarget target : targets) {
            if (target.contains(mouseX, mouseY)) {
                target.accept(carried.what());
                return true;
            }
        }

        return false;
    }

    /**
     * Whether a search box on this screen has the keyboard because the player put it there - clicked in or
     * typed. A box focused by the screen itself, on opening, does not count: there the search key would
     * otherwise only ever be typed as a letter.
     */
    public boolean isTypingInSearch() {
        return false;
    }

    /**
     * The box the search key writes into. The first one by default; a screen with several says which.
     */
    @Nullable
    protected KeySearchTarget getSearchTargetForKey() {
        final List<KeySearchTarget> targets = this.getKeySearchTargets();
        return targets.isEmpty() ? null : targets.get(0);
    }

    /**
     * What the cursor is over: something in HEI's list or bookmarks, a key the screen draws outside slots, or
     * a slot, with a placeholder read as the key it stands for.
     */
    @Nullable
    private AEKey getHoveredKey(final int mouseX, final int mouseY) {
        final AEKey inHei = Integrations.jei().getHoveredKey();
        if (inHei != null) {
            return inHei;
        }

        if (this instanceof IKeyUnderMouse source) {
            final AEKey drawn = source.getKeyUnderMouse(mouseX, mouseY);
            if (drawn != null) {
                return drawn;
            }
        }

        final Slot slot = this.getSlotUnderMouse();
        final GenericStack inSlot = slot == null ? null : GenericStack.resolveItemStack(slot.getStack());
        return inSlot == null ? null : inSlot.what();
    }

    /**
     * Puts the name of what the cursor is over into this screen's search box, for the search key.
     *
     * @return whether it did, so the key goes no further.
     */
    public boolean searchForHovered(final int mouseX, final int mouseY) {
        if (this.isTypingInSearch()) {
            return false;
        }

        final KeySearchTarget target = this.getSearchTargetForKey();
        if (target == null) {
            return false;
        }

        final AEKey hovered = this.getHoveredKey(mouseX, mouseY);
        if (hovered == null) {
            return false;
        }

        target.accept(hovered);
        return true;
    }

    /**
     * The keep-search button every screen with a search box wears. One client setting answers for all of
     * them, so the click is the same everywhere and lives here rather than five times over.
     *
     * @return whether the click was that button's.
     */
    protected boolean toggleSearchKeep(final GuiButton btn, @Nullable final GuiImgButton keep) {
        if (keep == null || btn != keep) {
            return false;
        }

        final Enum next = Platform.rotateEnum(keep.getCurrentValue(), Mouse.isButtonDown(1),
                Settings.SEARCH_KEEP.getPossibleValues());
        AEClientConfig.instance().getConfigManager().putSetting(Settings.SEARCH_KEEP, next);
        keep.set(next);
        return true;
    }

    protected boolean allowsTypedAmount(final Slot slot) {
        if (!slot.getHasStack()) {
            return false;
        }

        // A disconnected slot is a remote inventory, and which one depends on the screen: the Interface
        // Configuration Terminal reaches an interface's config, where an amount means what it means on
        // the interface's own screen, while the Pattern Access Terminal reaches its patterns, which have no
        // amount at all. The server only ever answers for the first of the two.
        if (slot instanceof SlotDisconnected) {
            return this.inventorySlots instanceof ContainerInterfaceConfigurationTerminal;
        }

        if (this.inventorySlots instanceof ContainerPatternEncoder) {
            // Asked of the square rather than of the mode: a grid that stands for a bench's slots holds one
            // item in each, whether it is AE2's three-by-three or an addon's nine-by-nine.
            return !(slot instanceof SlotFakeCraftingMatrix);
        }

        // An ME Interface stocks its config up to the slot's capacity - 512 items, or 32 buckets.
        return this.inventorySlots instanceof ContainerInterface;
    }

    private List<Slot> getInventorySlots() {
        return this.inventorySlots.inventorySlots;
    }

    @Override
    public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
        // The click a refused drag hands back arrives in the same input pass that armed this, well before
        // the next frame - so anything still armed here was armed by a drag that ended some other way, Esc
        // among them, and no longer stands for a click that is coming.
        this.ignoreGhostDropClick = false;

        super.drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);

        GlStateManager.pushMatrix();
        GlStateManager.translate(this.guiLeft, this.guiTop, 0.0F);
        GlStateManager.enableDepth();
        for (final GuiCustomSlot c : this.guiSlots) {
            this.drawGuiSlot(c, mouseX, mouseY, partialTicks);
        }
        GlStateManager.disableDepth();
        for (final GuiCustomSlot c : this.guiSlots) {
            this.drawTooltip(c, mouseX - this.guiLeft, mouseY - this.guiTop);
        }
        GlStateManager.popMatrix();

        this.renderHoveredToolTip(mouseX, mouseY);
        this.drawEmptySlotTooltip(mouseX, mouseY);
        this.drawCarriedSlotTooltip(mouseX, mouseY);

        for (final Object c : this.buttonList) {
            if (c instanceof ITooltip) {
                this.drawTooltip((ITooltip) c, mouseX, mouseY);
            }
        }

        for (final Object o : this.labelList) {
            if (o instanceof ITooltip) {
                this.drawTooltip((ITooltip) o, mouseX, mouseY);
            }
        }
        GlStateManager.enableDepth();
        GlStateManager.disableDepth();
    }

    /**
     * Says what an empty slot is for, which the vanilla tooltip cannot: it only ever describes an item, so a
     * slot waiting to be filled explains itself to nobody. Slots that want this hand it a line through
     * {@link AppEngSlot#setEmptyTooltip}; the rest stay silent.
     */
    private void drawEmptySlotTooltip(final int mouseX, final int mouseY) {
        if (!(this.hoveredSlot instanceof AppEngSlot) || this.hoveredSlot.getHasStack()) {
            return;
        }

        if (!this.mc.player.inventory.getItemStack().isEmpty()) {
            return;
        }

        final String message = ((AppEngSlot) this.hoveredSlot).getTooltip();
        if (message != null) {
            this.drawTooltip(mouseX, mouseY, message);
        }
    }

    /** A drag has begun. Only an item is remembered: a bare fluid has no container to tell it apart from. */
    static void ghostDragBegan(final Object ingredient) {
        ghostDragged = ingredient instanceof ItemStack ? (ItemStack) ingredient : ItemStack.EMPTY;
    }

    static void ghostDragEnded() {
        ghostDragged = ItemStack.EMPTY;
    }

    /**
     * The hints for the hovered slot, drawn on their own. Only while the cursor is carrying something:
     * vanilla shows no tooltip at all then, so nothing is being covered up, and that is exactly when the
     * clicks worth explaining differ from the ordinary ones. With an empty hand the same lines are appended
     * to the item's own tooltip instead, by {@link #getItemToolTip}.
     */
    private void drawCarriedSlotTooltip(final int mouseX, final int mouseY) {
        if (this.mc.player.inventory.getItemStack().isEmpty() && ghostDragged.isEmpty()) {
            return;
        }

        // A ghost is dragged with an empty hand, so vanilla does draw the hovered item's own tooltip and
        // the hints belong on the end of that instead of over it
        if (!ghostDragged.isEmpty() && this.hoveredSlot != null && this.hoveredSlot.getHasStack()) {
            return;
        }

        final List<String> hints = this.slotHints(this.hoveredSlot);
        if (!hints.isEmpty()) {
            this.drawHoveringText(hints, mouseX, mouseY, this.fontRenderer);
        }
    }

    /**
     * An item's own tooltip with the slot's hints under it. Every screen of the mod that draws an item
     * tooltip by hand goes through here, so the hints are always the last lines of it rather than landing
     * in the middle of whatever that screen adds. The stack goes to the tooltip events as vanilla's own item
     * tooltip passes it, so mods that draw over a tooltip (Thaumcraft's aspects) know what it is for.
     */
    protected final void drawSlotTooltip(final ItemStack stack, final List<String> lines, final int x, final int y) {
        lines.addAll(this.slotHints(this.hoveredSlot));
        final FontRenderer font = stack.getItem().getFontRenderer(stack);
        GuiUtils.preItemToolTip(stack);
        this.drawHoveringText(lines, x, y, font == null ? this.fontRenderer : font);
        GuiUtils.postItemToolTip();
    }

    @Override
    protected void renderToolTip(final ItemStack stack, final int x, final int y) {
        final List<String> hints = this.slotHints(this.hoveredSlot);
        if (hints.isEmpty()) {
            super.renderToolTip(stack, x, y);
            return;
        }

        final List<String> lines = this.getItemToolTip(stack);
        lines.addAll(hints);

        final FontRenderer font = stack.getItem().getFontRenderer(stack);
        GuiUtils.preItemToolTip(stack);
        this.drawHoveringText(lines, x, y, font == null ? this.fontRenderer : font);
        GuiUtils.postItemToolTip();
    }

    public List<Rectangle> getJEIExclusionArea() {
        return Collections.emptyList();
    }

    /**
     * Reports one button to HEI, so that its item list is kept off it. Only the buttons a screen draws
     * outside its own window need this - HEI already leaves the window alone.
     */
    protected static void addButtonArea(final List<Rectangle> area, final GuiButton button) {
        if (button != null && button.visible) {
            area.add(new Rectangle(button.x - 1, button.y - 1, button.width + 2, button.height + 2));
        }
    }

    /**
     * @return what the cursor is carrying inside it, if the mod knows how to pour that out - a bucket, a
     *         tank, whatever an addon has registered a strategy for. Null for an empty hand and for an
     *         ordinary item, in which case clicking a filter slot sets the filter to the item itself.
     */
    @Nullable
    private GenericStack heldContents() {
        return ContainerItemStrategies.getContainedStack(this.mc.player.inventory.getItemStack());
    }

    /**
     * @return true if a left click would set this filter slot to what the cursor's container holds, rather
     *         than to the container itself. A slot that cannot stand for those contents takes the container,
     *         which is an ordinary item: a crafting pattern's grid is a vanilla recipe, and a vanilla recipe
     *         is made of items.
     */
    private boolean setsToHeldContents(final Slot slot) {
        final GenericStack held = this.heldContents();

        return held != null && (!(slot instanceof SlotFake fake) || fake.acceptedKeys().matches(held.what()));
    }

    /**
     * @return true if the HEI drop being handled right now came from the right mouse button, meaning the
     *         container item itself is wanted rather than its contents - the same rule as clicking a fake
     *         slot by hand.
     *         <p>
     *         HEI hands a {@code Target} no button, so the live mouse state is the only thing left to read.
     *         It is accurate because {@code accept} runs synchronously inside the click that ends the drag,
     *         while that button is still down.
     */
    protected static boolean dropsContainerItself() {
        return Mouse.getEventButton() == 1 || Mouse.isButtonDown(1);
    }

    /**
     * A drop target over each filter slot of the screen, for a screen answering {@code IJEIGhostIngredients}.
     * {@code targetSlots} is refilled with the slot behind each target, which a shift-click from HEI looks up.
     */
    protected List<IGhostIngredientHandler.Target<?>> fakeSlotTargets(final Object ingredient,
            final Map<IGhostIngredientHandler.Target<?>, Object> targetSlots) {
        targetSlots.clear();

        // Whether a filter can take this at all; which value goes in waits for the button that ends the drag.
        if (filterPayloadOf(ingredient) == null) {
            return Collections.emptyList();
        }

        List<IGhostIngredientHandler.Target<?>> targets = new ArrayList<>();
        for (Slot inventorySlot : this.inventorySlots.inventorySlots) {
            // A filter slot takes any kind of content, not only an item: config inventories hold any key.
            if (!(inventorySlot instanceof SlotFake slot)) {
                continue;
            }
            IGhostIngredientHandler.Target<Object> targetItem = new IGhostIngredientHandler.Target<>() {
                @Override
                public Rectangle getArea() {
                    if (slot.isSlotEnabled()) {
                        return new Rectangle(getGuiLeft() + slot.xPos, getGuiTop() + slot.yPos, 16, 16);
                    }
                    return new Rectangle();
                }

                @Override
                public void accept(Object ingredient) {
                    final GenericStack payload = filterPayloadOf(ingredient);
                    if (payload == null || !slot.isSlotEnabled()) {
                        return;
                    }
                    try {
                        NetworkHandler.instance().sendToServer(
                                new PacketInventoryAction(InventoryAction.PLACE_JEI_GHOST_ITEM, slot, payload));
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            };
            targets.add(targetItem);
            targetSlots.putIfAbsent(targetItem, slot);
        }
        return targets;
    }

    /**
     * What dropping an ingredient on a filter slot puts there. Same rule as clicking the slot by hand: left
     * button takes what a container HOLDS, right button the container itself - a bucket filter matches a
     * bucket in a chest, not water in a tank. Anything that is not an item goes in as itself.
     */
    @Nullable
    private static GenericStack filterPayloadOf(final Object ingredient) {
        if (!(ingredient instanceof ItemStack stack)) {
            return IngredientConverters.toStack(ingredient);
        }
        if (stack.isEmpty()) {
            return null;
        }
        if (!dropsContainerItself()) {
            final GenericStack contained = ContainerItemStrategies.getContainedStack(stack);
            if (contained != null && contained.amount() > 0) {
                return contained;
            }
        }
        // Resolve rather than read, per CONTRACT.md §9.1d.
        return GenericStack.resolveItemStack(stack);
    }

    protected void drawGuiSlot(GuiCustomSlot slot, int mouseX, int mouseY, float partialTicks) {
        if (slot.isSlotEnabled()) {
            final int left = slot.xPos();
            final int top = slot.yPos();
            final int right = left + slot.getWidth();
            final int bottom = top + slot.getHeight();

            slot.drawContent(this.mc, mouseX, mouseY, partialTicks);

            if (this.isPointInRegion(left, top, slot.getWidth(), slot.getHeight(), mouseX, mouseY) && slot.canClick(this.mc.player)) {
                GlStateManager.disableLighting();
                GlStateManager.colorMask(true, true, true, false);
                this.drawGradientRect(left, top, right, bottom, -2130706433, -2130706433);
                GlStateManager.colorMask(true, true, true, true);
                GlStateManager.enableLighting();
            }
        }
    }

    protected void drawTooltip(ITooltip tooltip, int mouseX, int mouseY) {
        final int x = tooltip.xPos(); // ((GuiImgButton) c).x;
        int y = tooltip.yPos(); // ((GuiImgButton) c).y;

        if (x < mouseX && x + tooltip.getWidth() > mouseX && tooltip.isVisible()) {
            if (y < mouseY && y + tooltip.getHeight() > mouseY) {
                if (y < 15) {
                    y = 15;
                }

                final String msg = tooltip.getMessage();
                if (msg != null) {
                    // Just off the widget's right edge, whatever it is wide. This used to be a fixed 11
                    // pixels, which is the middle of the 16-wide icon buttons that were the only things
                    // wearing a tooltip - a wider button had its explanation land on top of itself.
                    this.drawTooltip(x + tooltip.getWidth() - 5, y + 4, msg);
                }
            }
        }
    }

    protected void drawTooltip(int x, int y, String message) {
        String[] lines = message.split("\n");
        this.drawTooltip(x, y, Arrays.asList(lines));
    }

    protected void drawTooltip(int x, int y, List<String> lines) {
        if (lines.isEmpty()) {
            return;
        }

        // For an explanation of the formatting codes, see http://minecraft.gamepedia.com/Formatting_codes
        lines = Lists.newArrayList(lines); // Make a copy

        // Make the first line white
        lines.set(0, TextFormatting.WHITE + lines.get(0));

        // All lines after the first are colored gray
        for (int i = 1; i < lines.size(); i++) {
            lines.set(i, TextFormatting.GRAY + lines.get(i));
        }

        this.drawHoveringText(lines, x, y, this.fontRenderer);
    }

    @Override
    protected final void drawGuiContainerForegroundLayer(final int x, final int y) {
        final int ox = this.guiLeft; // (width - xSize) / 2;
        final int oy = this.guiTop; // (height - ySize) / 2;
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        if (this.getScrollBar() != null) {
            this.getScrollBar().draw(this);
        }

        this.drawFG(ox, oy, x, y);
    }

    public abstract void drawFG(int offsetX, int offsetY, int mouseX, int mouseY);

    @Override
    protected final void drawGuiContainerBackgroundLayer(final float f, final int x, final int y) {
        final int ox = this.guiLeft; // (width - xSize) / 2;
        final int oy = this.guiTop; // (height - ySize) / 2;
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        this.drawBG(ox, oy, x, y);

        final List<Slot> slots = this.getInventorySlots();
        for (final Slot slot : slots) {
            if (slot instanceof IOptionalSlot) {
                final IOptionalSlot optionalSlot = (IOptionalSlot) slot;
                if (optionalSlot.isRenderDisabled()) {
                    final AppEngSlot aeSlot = (AppEngSlot) slot;
                    if (aeSlot.isSlotEnabled()) {
                        this.drawTexturedModalRect(ox + aeSlot.xPos - 1, oy + aeSlot.yPos - 1, optionalSlot.getSourceX() - 1, optionalSlot.getSourceY() - 1, 18, 18);
                    } else {
                        GlStateManager.color(1.0F, 1.0F, 1.0F, 0.4F);
                        GlStateManager.enableBlend();
                        this.drawTexturedModalRect(ox + aeSlot.xPos - 1, oy + aeSlot.yPos - 1, optionalSlot.getSourceX() - 1, optionalSlot.getSourceY() - 1, 18, 18);
                        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                    }
                }
            }
        }

        for (final GuiCustomSlot slot : this.guiSlots) {
            slot.drawBackground(ox, oy);
        }
    }

    /**
     * Lays the screen out again - buttons, slots and everything else {@code initGui} builds - once the mouse
     * event that asked for it is over.
     * <p>
     * Vanilla walks {@code buttonList} to its end without stopping after a button's action has run, so a list
     * rebuilt from inside {@code actionPerformed} is walked on into: a button the new layout has just moved
     * under the cursor is pressed by a click that was aimed at something else, which is what pressing the
     * terminal style button used to do to the one below it. The list a click is dispatched over is therefore
     * always the one that was on screen when the button went down. Outside a mouse event there is nothing to
     * wait for and the work happens at once.
     */
    protected final void refreshLayout() {
        this.layoutDirty = true;

        if (!this.handlingMouse) {
            this.applyPendingLayout();
        }
    }

    private void applyPendingLayout() {
        if (this.layoutDirty) {
            this.layoutDirty = false;
            this.buttonList.clear();
            this.initGui();
        }
    }

    /**
     * Hands a rebuilt text field what the one it replaces was holding: the text, the caret, the selection and
     * the keyboard. {@code initGui} is not only an opening - it runs again on a window resize and on every
     * {@link #refreshLayout()} - so only a field's first build starts from what was kept or from a setting.
     */
    protected static void carryOver(final MEGuiTextField from, final MEGuiTextField to) {
        to.setText(from.getText(), true);
        to.setCursorPosition(from.getCursorPosition());
        to.setSelectionPos(from.getSelectionEnd());
        to.setFocused(from.isFocused());
        to.setTypedIn(from.isTypedIn());
    }

    /**
     * The click that ends a refused HEI drag is about to arrive; it is the drag's, not the player's. Called
     * from {@link AEGuiHandler#onComplete()}, which HEI runs before handing the click back.
     */
    void ignoreGhostDropClick() {
        this.ignoreGhostDropClick = true;
    }

    @Override
    protected void mouseClicked(final int xCoord, final int yCoord, final int btn) throws IOException {
        if (this.ignoreGhostDropClick) {
            this.ignoreGhostDropClick = false;
            return;
        }

        this.drag_click.clear();
        this.dragRemote.clear();
        this.dragFirstRemote = null;

        // The slot pressed is where a drag starts: the drag does not send it again, and while the drag stays on
        // it the release is the one click.
        final Slot pressed = this.getSlot(xCoord, yCoord);
        if (pressed instanceof SlotFake) {
            this.drag_click.add(pressed);
        } else if (pressed instanceof SlotDisconnected remote) {
            this.dragRemote.add(remoteKey(remote));
            this.dragFirstRemote = remote;
        }

        if (btn == 0 && this.searchForCarried(xCoord, yCoord)) {
            return;
        }

        if (btn == 1) {
            for (final Object o : this.buttonList) {
                final GuiButton guibutton = (GuiButton) o;
                if (guibutton.mousePressed(this.mc, xCoord, yCoord)) {
                    super.mouseClicked(xCoord, yCoord, 0);
                    return;
                }
            }
        }

        for (GuiCustomSlot slot : this.guiSlots) {
            if (this.isPointInRegion(slot.xPos(), slot.yPos(), slot.getWidth(), slot.getHeight(), xCoord, yCoord) && slot.canClick(this.mc.player)) {
                slot.slotClicked(this.mc.player.inventory.getItemStack(), btn);
            }
        }

        if (this.getScrollBar() != null) {
            this.getScrollBar().click(this, xCoord - this.guiLeft, yCoord - this.guiTop);
        }

        super.mouseClicked(xCoord, yCoord, btn);
    }

    /**
     * A button beside the window is part of it: vanilla would count a click on one as a click outside, and the
     * stack on the cursor would be thrown out.
     */
    @Override
    protected boolean hasClickedOutside(final int mouseX, final int mouseY, final int guiLeft, final int guiTop) {
        for (final GuiButton button : this.buttonList) {
            if (button.visible && mouseX >= button.x && mouseY >= button.y && mouseX < button.x + button.width
                    && mouseY < button.y + button.height) {
                return false;
            }
        }
        return super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        // After the release is handled: it asks whether a drag already did its work.
        super.mouseReleased(mouseX, mouseY, state);

        this.drag_click.clear();
        this.dragRemote.clear();
        this.dragFirstRemote = null;
        this.haltDragging = false;
    }

    @Override
    protected void mouseClickMove(final int x, final int y, final int c, final long d) {
        final Slot slot = this.getSlot(x, y);
        final ItemStack itemstack = this.mc.player.inventory.getItemStack();

        if (this.getScrollBar() != null) {
            this.getScrollBar().click(this, x - this.guiLeft, y - this.guiTop);
        }

        // A drag that stays on the slot it started on is no drag: the release sends the click. Once it reaches a
        // second slot, the first is sent with it, each further one as it is entered, and the release sends nothing.
        if (slot instanceof SlotFake && !itemstack.isEmpty()) {
            if (this.drag_click.add(slot)) {
                if (this.drag_click.size() == 2) {
                    for (final Slot dr : this.drag_click) {
                        this.sendFakeDrag(dr, c);
                    }
                } else if (this.drag_click.size() > 2) {
                    this.sendFakeDrag(slot, c);
                }
            }
        } else if (slot instanceof SlotDisconnected remote) {
            if (!haltDragging && this.dragRemote.add(remoteKey(remote))) {
                if (this.dragFirstRemote == null) {
                    this.dragFirstRemote = remote;
                }
                if (!itemstack.isEmpty()) {
                    if (this.dragRemote.size() == 2) {
                        this.placeRemote(this.dragFirstRemote);
                    }
                    if (this.dragRemote.size() >= 2) {
                        this.placeRemote(remote);
                    }
                } else if (isShiftKeyDown() && !slot.getStack().isEmpty()) {
                    // Each slot passed over once, by its own interface: the press already took the first one.
                    NetworkHandler.instance().sendToServer(new PacketInventoryAction(InventoryAction.SHIFT_CLICK,
                            slot.getSlotIndex(), remote.getSlot().getId()));
                }
            }
        } else {
            super.mouseClickMove(x, y, c, d);
        }
    }

    private void sendFakeDrag(final Slot slot, final int button) {
        final InventoryAction action = button != 0 ? InventoryAction.PLACE_SINGLE
                : this.setsToHeldContents(slot) ? InventoryAction.EMPTY_ITEM : InventoryAction.PICKUP_OR_SET_DOWN;
        NetworkHandler.instance().sendToServer(new PacketInventoryAction(action, slot.slotNumber, 0));
    }

    private void placeRemote(final SlotDisconnected slot) {
        if (slot.getStack().isEmpty()) {
            final InventoryAction action = slot.getSlotStackLimit() == 1
                    ? InventoryAction.SPLIT_OR_PLACE_SINGLE
                    : InventoryAction.PICKUP_OR_SET_DOWN;
            NetworkHandler.instance().sendToServer(new PacketInventoryAction(action, slot.getSlotIndex(), slot.getSlot().getId()));
        }
    }

    private static Map.Entry<Long, Integer> remoteKey(final SlotDisconnected slot) {
        return new AbstractMap.SimpleImmutableEntry<>(slot.getSlot().getId(), slot.getSlotIndex());
    }

    // TODO 1.9.4 aftermath - Whole ClickType thing, to be checked.
    @Override
    protected void handleMouseClick(final Slot slot, final int slotIdx, final int mouseButton, final ClickType clickType) {
        final EntityPlayer player = Minecraft.getMinecraft().player;

        // A slot holding real stock of a key the player cannot pick up - an interface's fluid. Left click
        // fills what is held from that slot, right click empties into it; same convention as a terminal row.
        // Anything else falls through to the ordinary item handling, so the item slots are untouched.
        if (slot instanceof SlotGenericStorage && clickType == ClickType.PICKUP && !player.inventory.getItemStack().isEmpty()) {
            final GenericStack held = GenericStack.resolveItemStack(player.inventory.getItemStack());
            final boolean holdsContainer = ContainerItemStrategies.getContainedStack(player.inventory.getItemStack()) != null;
            final GenericStack inSlot = GenericStack.unwrapItemStack(slot.getStack());

            if (mouseButton == 0 && inSlot != null && ContainerItemStrategies.isKeySupported(inSlot.what())) {
                NetworkHandler.instance().sendToServer(new PacketInventoryAction(InventoryAction.FILL_ITEM, slotIdx, 0));
                return;
            }
            if (mouseButton == 1 && holdsContainer && held != null) {
                NetworkHandler.instance().sendToServer(new PacketInventoryAction(InventoryAction.EMPTY_ITEM, slotIdx, 0));
                return;
            }
        }

        // Shift+right-click a filled container in the player's own inventory: pour it into the network
        // instead of just shift-transferring the container itself, same as right-clicking it works on a
        // terminal row. Shift+left-click is untouched - it stays the ordinary shift-transfer. Ctrl empties
        // the whole stack instead of just one container.
        if ((slot instanceof SlotPlayerInv || slot instanceof SlotPlayerHotBar) && clickType == ClickType.QUICK_MOVE
                && mouseButton == 1 && slot.getHasStack()
                && ContainerItemStrategies.getContainedStack(slot.getStack()) != null) {
            NetworkHandler.instance().sendToServer(new PacketInventoryAction(InventoryAction.SHIFT_EMPTY_ITEM,
                    slotIdx, isCtrlKeyDown() ? 1 : 0));
            return;
        }

        if (slot instanceof SlotFake) {
            if (mouseButton == 2 && this.allowsTypedAmount(slot)) {
                NetworkHandler.instance().sendToServer(new PacketInventoryAction(InventoryAction.SET_AMOUNT, slotIdx, 0));
                return;
            }

            final InventoryAction action;
            if (mouseButton == 1) {
                action = InventoryAction.SPLIT_OR_PLACE_SINGLE;
            } else if (this.setsToHeldContents(slot)) {
                // Left-clicking a filter slot with a bucket or tank in hand sets the filter to what it
                // HOLDS, not to the container. Right click still places the container itself, so an item
                // filter can still be set to a bucket - that is the only way to tell the two apart, since a
                // bucket is a perfectly ordinary item everywhere else.
                action = InventoryAction.EMPTY_ITEM;
            } else {
                action = InventoryAction.PICKUP_OR_SET_DOWN;
            }

            if (this.drag_click.size() > 1) {
                return;
            }

            PacketInventoryAction p = new PacketInventoryAction(action, slotIdx, 0);
            NetworkHandler.instance().sendToServer(p);
            return;
        }

        if (slot instanceof SlotPatternTerm) {
            if (mouseButton == 6) {
                return; // prevent weird double clicks..
            }

            try {
                NetworkHandler.instance().sendToServer(((SlotPatternTerm) slot).getRequest(isShiftKeyDown()));
            } catch (final IOException e) {
                AELog.debug(e);
            }
        } else if (slot instanceof SlotCraftingTerm) {
            if (mouseButton == 6) {
                return; // prevent weird double clicks..
            }

            InventoryAction action = null;
            if (isShiftKeyDown()) {
                action = InventoryAction.CRAFT_SHIFT;
            } else {
                // Craft stack on right-click, craft single on left-click
                action = (mouseButton == 1) ? InventoryAction.CRAFT_STACK : InventoryAction.CRAFT_ITEM;
            }

            final PacketInventoryAction p = new PacketInventoryAction(action, slotIdx, 0);
            NetworkHandler.instance().sendToServer(p);

            return;
        }

        if (Keyboard.isKeyDown(Keyboard.KEY_SPACE)) {
            if (this.enableSpaceClicking()) {
                GridInventoryEntry entry = null;
                if (slot instanceof SlotME) {
                    entry = ((SlotME) slot).getEntry();
                }

                int slotNum = this.getInventorySlots().size();

                if (!(slot instanceof SlotME) && slot != null) {
                    slotNum = slot.slotNumber;
                }

                ((AEBaseContainer) this.inventorySlots).setTargetStack(entry == null ? null : entry.getWhat());
                final PacketInventoryAction p = new PacketInventoryAction(InventoryAction.MOVE_REGION, slotNum, 0);
                NetworkHandler.instance().sendToServer(p);
                return;
            }
        }

        if (slot instanceof SlotDisconnected) {
            if (this.dragRemote.size() > 1) {
                return;
            }

            // Same middle click as a filter slot on the interface's own screen, on the screen that reaches
            // that very config inventory.
            if (mouseButton == 2 && this.allowsTypedAmount(slot)) {
                NetworkHandler.instance().sendToServer(new PacketInventoryAction(InventoryAction.SET_AMOUNT,
                        slot.getSlotIndex(), ((SlotDisconnected) slot).getSlot().getId()));
                return;
            }

            InventoryAction action = null;

            switch (clickType) {
                case PICKUP: // pickup / set-down.
                    if (mouseButton == 1) {
                        action = InventoryAction.SPLIT_OR_PLACE_SINGLE;
                    } else if (this.setsToHeldContents(slot)) {
                        // Left click configures this slot to what the held container *holds*; right click
                        // still places the container itself. Same rule a SlotFake has followed since stage
                        // 0 - the config terminal writes into the very same config inventory, it just
                        // reaches it through a different slot type and so was missed.
                        action = InventoryAction.EMPTY_ITEM;
                    } else {
                        action = InventoryAction.PICKUP_OR_SET_DOWN;
                    }
                    break;
                case QUICK_MOVE:
                    action = (mouseButton == 1) ? InventoryAction.PICKUP_SINGLE : InventoryAction.SHIFT_CLICK;
                    break;

                case CLONE: // creative dupe:

                    if (player.capabilities.isCreativeMode) {
                        action = InventoryAction.CREATIVE_DUPLICATE;
                    }

                    break;

                default:
                case THROW: // drop item:
            }

            if (action != null) {
                final PacketInventoryAction p = new PacketInventoryAction(action, slot.getSlotIndex(), ((SlotDisconnected) slot).getSlot().getId());
                NetworkHandler.instance().sendToServer(p);
            }

            return;
        }

        if (slot instanceof SlotME) {
            InventoryAction action = null;
            GridInventoryEntry entry = null;

            switch (clickType) {
                case PICKUP: // pickup / set-down.
                    action = (mouseButton == 1) ? InventoryAction.SPLIT_OR_PLACE_SINGLE : InventoryAction.PICKUP_OR_SET_DOWN;
                    entry = ((SlotME) slot).getEntry();

                    if (entry != null
                            && action == InventoryAction.PICKUP_OR_SET_DOWN
                            && (entry.getStoredAmount() == 0 || GuiScreen.isAltKeyDown())
                            && player.inventory.getItemStack().isEmpty()) {
                        action = InventoryAction.AUTO_CRAFT;
                    }

                    // A row the player cannot pick up by hand - a fluid - but can carry away in a container.
                    // Left click fills what is held from the network; with an empty hand the server borrows
                    // an empty container out of storage and fills that instead. Never overrides AUTO_CRAFT,
                    // which is what an empty hand on a craftable-but-unstocked row already means. Anything
                    // held that is no container for it goes into the network, as on an item's row.
                    final ItemStack held = player.inventory.getItemStack();
                    if (mouseButton == 0 && entry != null && action != InventoryAction.AUTO_CRAFT
                            && ContainerItemStrategies.isKeySupported(entry.getWhat())
                            && (held.isEmpty()
                                    || ContainerItemStrategies.openContext(held, entry.getWhat().getType()) != null)) {
                        action = InventoryAction.FILL_ITEM;
                    } else if (mouseButton == 1 && !player.inventory.getItemStack().isEmpty()
                            && ContainerItemStrategies.getContainedStack(player.inventory.getItemStack()) != null) {
                        // Right click empties a held container into the network. Gated on the held item
                        // actually containing something, so right-clicking with an ordinary stack still
                        // places a single item as it always did - a bucket is a normal item everywhere else.
                        action = InventoryAction.EMPTY_ITEM;
                    }

                    break;
                case QUICK_MOVE:
                    action = (mouseButton == 1) ? InventoryAction.PICKUP_SINGLE : InventoryAction.SHIFT_CLICK;
                    entry = ((SlotME) slot).getEntry();
                    break;

                case CLONE: // creative dupe:

                    entry = ((SlotME) slot).getEntry();
                    if (entry != null && entry.isCraftable()) {
                        action = InventoryAction.AUTO_CRAFT;
                    } else if (player.capabilities.isCreativeMode) {
                        final GridInventoryEntry slotItem = ((SlotME) slot).getEntry();
                        if (slotItem != null) {
                            action = InventoryAction.CREATIVE_DUPLICATE;
                        }
                    }
                    break;

                default:
                case THROW: // drop item:
            }

            if (action != null) {
                ((AEBaseContainer) this.inventorySlots).setTargetStack(entry == null ? null : entry.getWhat());
                // Ctrl fills/empties the whole held stack of containers instead of just one.
                final long id = (action == InventoryAction.EMPTY_ITEM || action == InventoryAction.FILL_ITEM) && isCtrlKeyDown() ? 1 : 0;
                final PacketInventoryAction p = new PacketInventoryAction(action, this.getInventorySlots().size(), id);
                NetworkHandler.instance().sendToServer(p);
            }

            return;
        }

        if (!this.disableShiftClick && isShiftKeyDown() && mouseButton == 0) {
            this.disableShiftClick = true;

            if (this.dbl_whichItem.isEmpty() || this.bl_clicked != slot || this.dbl_clickTimer.elapsed(TimeUnit.MILLISECONDS) > 250) {
                // some simple double click logic.
                this.bl_clicked = slot;
                this.dbl_clickTimer = Stopwatch.createStarted();
                if (slot != null) {
                    this.dbl_whichItem = slot.getHasStack() ? slot.getStack().copy() : ItemStack.EMPTY;
                } else {
                    this.dbl_whichItem = ItemStack.EMPTY;
                }
            } else if (!this.dbl_whichItem.isEmpty()) {
                // a replica of the weird broken vanilla feature.

                final List<Slot> slots = this.getInventorySlots();
                for (final Slot inventorySlot : slots) {
                    if (inventorySlot != null && inventorySlot.canTakeStack(this.mc.player) && inventorySlot.getHasStack() && inventorySlot.isSameInventory(slot) && Container.canAddItemToSlot(inventorySlot, this.dbl_whichItem, true)) {
                        this.handleMouseClick(inventorySlot, inventorySlot.slotNumber, 0, ClickType.QUICK_MOVE);
                    }
                }
                this.dbl_whichItem = ItemStack.EMPTY;
            }

            this.disableShiftClick = false;
        }

        super.handleMouseClick(slot, slotIdx, mouseButton, clickType);
    }

    /**
     * What a click on this slot would do, for the clicks nothing on screen shows. Kept beside
     * {@link #handleMouseClick}, because that method is the vocabulary being written down here: a branch
     * added there is a line to add here, and the two drift the moment they live apart.
     *
     * <p>Only ever the actions the cursor's present state actually offers. A hint for something that would
     * not happen if it were followed is worse than no hint.</p>
     */
    private List<String> slotHints(final Slot slot) {
        final List<String> hints = new ArrayList<>();
        if (slot == null) {
            return hints;
        }

        if (!ghostDragged.isEmpty()) {
            return ghostHints(slot);
        }

        final ItemStack carried = this.mc.player.inventory.getItemStack();
        final GenericStack held = this.heldContents();

        // Ctrl fills or empties every container on the cursor at once, and only a terminal row reads it.
        final boolean wholeStack = slot instanceof SlotME && carried.getCount() > 1;

        // Left fills what is held from the network - with an empty hand, out of a container the network finds
        // for itself. An empty bucket counts: what matters is whether the thing on the cursor can take this,
        // not whether it already holds some. A craftable row with nothing stored orders a craft instead, and
        // says so without any help from here.
        final GenericStack stored = storedContents(slot);
        final boolean fills = stored != null && ContainerItemStrategies.isKeySupported(stored.what())
                && !this.ordersCraftInstead(slot) && (carried.isEmpty() || accepts(carried, stored));

        if (fills) {
            hints.add(line(ButtonToolTips.ExtractAction, Tooltips.click(0), nameOf(stored.what())));

            if (wholeStack) {
                hints.add(line(ButtonToolTips.ExtractAllAction, named(ButtonToolTips.CtrlLeftClick)));
            }
        } else if (held != null && slot instanceof SlotME) {
            // Nothing here to fill it from, so left stores the container itself. Worth saying only because
            // the right click on the same slot does something else entirely with the same item.
            hints.add(line(ButtonToolTips.StoreAction, Tooltips.click(0), nameOf(carried)));
        }

        // Right pours what is held into the network whatever the slot itself holds, empty row included.
        if (held != null && (slot instanceof SlotME || slot instanceof SlotGenericStorage)) {
            hints.add(line(ButtonToolTips.DepositAction, Tooltips.click(1), nameOf(held.what())));

            if (wholeStack) {
                hints.add(line(ButtonToolTips.DepositAllAction, named(ButtonToolTips.CtrlRightClick)));
            }
        }

        // Middle orders a craft, whatever is held and whatever the row has in stock. The row marks itself
        // craftable - the word "Craft" in place of an amount, or a small plus beside one - but a mark says
        // only that it can be done, never by which click.
        if (slot instanceof SlotME && AEClientConfig.instance().isShowCraftableTooltip()) {
            final GridInventoryEntry craftable = ((SlotME) slot).getEntry();

            if (craftable != null && craftable.isCraftable()) {
                hints.add(line(ButtonToolTips.CraftAction, Tooltips.click(2)));
            }
        }

        if (slot instanceof SlotFake || slot instanceof SlotDisconnected) {
            // Both lines or neither: they are worth saying only as a pair, to tell apart two clicks that do
            // different things with the same item. Where the slot will not take the contents both buttons
            // place the container, and that is the ordinary visible action a filter slot never explains.
            if (this.setsToHeldContents(slot)) {
                hints.add(line(ButtonToolTips.SetAction, Tooltips.click(0), nameOf(held.what())));
                hints.add(line(ButtonToolTips.SetAction, Tooltips.click(1), nameOf(carried)));
            }

            if (this.allowsTypedAmount(slot)) {
                hints.add(line(ButtonToolTips.ModifyAmountAction, Tooltips.click(2)));
            }
        }

        // A filled container lying in the player's own inventory pours straight into the network, which is
        // the one place the action is invisible: the slot looks like any other.
        if ((slot instanceof SlotPlayerInv || slot instanceof SlotPlayerHotBar) && carried.isEmpty()) {
            final GenericStack inSlot = ContainerItemStrategies.getContainedStack(slot.getStack());
            if (inSlot != null) {
                hints.add(line(ButtonToolTips.DepositAction, named(ButtonToolTips.ShiftRightClick),
                        nameOf(inSlot.what())));

                if (slot.getStack().getCount() > 1) {
                    hints.add(line(ButtonToolTips.DepositAllAction, named(ButtonToolTips.CtrlShiftRightClick)));
                }
            }
        }

        return hints;
    }

    /**
     * What the two buttons would do with the ingredient HEI is dragging, which nothing else says: dropped
     * with the left button a filter slot takes what the container holds, with the right the container
     * itself. Worth a line only for a container the slot would take the contents of - everything else lands
     * the same whichever button ends the drag, and a hint for a difference that is not there is worse than
     * none.
     */
    private static List<String> ghostHints(final Slot slot) {
        final List<String> hints = new ArrayList<>();

        // Both kinds of filter slot, as everywhere else the two clicks are told apart: a terminal reaching
        // an inventory elsewhere takes a ghost exactly as the slot in front of the player does
        if (!(slot instanceof SlotFake || slot instanceof SlotDisconnected)
                || !((AppEngSlot) slot).isSlotEnabled()) {
            return hints;
        }

        final GenericStack contents = ContainerItemStrategies.getContainedStack(ghostDragged);
        if (contents == null) {
            return hints;
        }

        // Only a slot of this window can be asked what it would take; one standing for a remote inventory
        // answers for whatever is on the other end of it
        final AEKey what = contents.what();
        if (slot instanceof SlotFake && !((SlotFake) slot).acceptedKeys().matches(what)) {
            return hints;
        }

        hints.add(line(ButtonToolTips.SetAction, Tooltips.click(0), nameOf(what)));
        hints.add(line(ButtonToolTips.SetAction, Tooltips.click(1), nameOf(ghostDragged)));
        return hints;
    }

    private static String line(final ButtonToolTips format, final Object... args) {
        return Tooltips.action(format, args).getFormattedText();
    }

    /** A button chord the mouse-button vocabulary has no number for. */
    private static ITextComponent named(final ButtonToolTips chord) {
        return new TextComponentString(chord.getLocal());
    }

    /** Plain text, so that it takes the colour of the line it is written into. */
    private static String nameOf(final AEKey what) {
        return what.getDisplayName().getUnformattedText();
    }

    private static String nameOf(final ItemStack stack) {
        return stack.getDisplayName();
    }

    /** What the slot holds in the network's own terms, for the slots that stand for stored contents. */
    @Nullable
    private static GenericStack storedContents(final Slot slot) {
        if (slot instanceof SlotME) {
            final GridInventoryEntry entry = ((SlotME) slot).getEntry();
            return entry == null ? null : new GenericStack(entry.getWhat(), entry.getStoredAmount());
        }

        if (slot instanceof SlotGenericStorage) {
            return GenericStack.unwrapItemStack(slot.getStack());
        }

        return null;
    }

    /**
     * Whether what is on the cursor could take this, so that a hint never offers a click that would do
     * nothing - a full bucket over a water row cannot be filled any further, and an ordinary item is not a
     * container at all. Asked for as much as the row actually holds, because a bucket takes a bucketful or
     * nothing and would refuse a drop.
     */
    private static boolean accepts(final ItemStack carried, final GenericStack stored) {
        final ContainerItemStrategy.Context context = ContainerItemStrategies.openContext(carried,
                stored.what().getType());
        if (context == null) {
            return false;
        }

        final long room = Math.max(stored.amount(), stored.what().getType().getAmountPerUnit());
        return context.insert(stored.what(), room, Actionable.SIMULATE) > 0;
    }

    /** Whether an empty-handed left click on this row would order a craft rather than fill a container. */
    private boolean ordersCraftInstead(final Slot slot) {
        if (!(slot instanceof SlotME) || !this.mc.player.inventory.getItemStack().isEmpty()) {
            return false;
        }

        final GridInventoryEntry entry = ((SlotME) slot).getEntry();
        return entry != null && (entry.getStoredAmount() == 0 || isAltKeyDown());
    }

    @Override
    protected boolean checkHotbarKeys(final int keyCode) {
        // A digit typed into a field belongs to the field, wherever the cursor rests.
        if (this.isTextFieldFocused()) {
            return false;
        }

        final Slot theSlot = this.getSlotUnderMouse();

        // A filter holds an identity, not a stack: nothing to swap with, and vanilla would empty it.
        if (theSlot instanceof SlotFake) {
            return false;
        }

        if (this.mc.player.inventory.getItemStack().isEmpty() && theSlot != null) {
            for (int j = 0; j < 9; ++j) {
                if (keyCode == this.mc.gameSettings.keyBindsHotbar[j].getKeyCode()) {
                    // Found by class: every AppEngSlot reports the same dummy inventory, so comparing
                    // s.inventory to the player's matches nothing.
                    Slot hotbarSlot = null;
                    for (final Slot s : this.getInventorySlots()) {
                        if (s.getSlotIndex() != j) {
                            continue;
                        }
                        if (s instanceof SlotDisabled) {
                            return false;
                        }
                        if (s instanceof SlotPlayerHotBar) {
                            hotbarSlot = s;
                            break;
                        }
                    }

                    // getHasStack first: an empty slot also answers "cannot take", and taking into one is
                    // half of what this key does.
                    if (hotbarSlot != null && hotbarSlot.getHasStack() && !hotbarSlot.canTakeStack(this.mc.player)) {
                        return false;
                    }

                    // Vanilla's swap would hand over the whole oversized stack; ours leaves the rest behind.
                    final ItemStack inSlot = theSlot.getStack();
                    if (hotbarSlot != null && inSlot.getCount() > inSlot.getMaxStackSize()) {
                        NetworkHandler.instance().sendToServer(new PacketSwapSlots(hotbarSlot.slotNumber, theSlot.slotNumber));
                    } else {
                        this.handleMouseClick(theSlot, theSlot.slotNumber, j, ClickType.SWAP);
                    }
                    return true;
                }
            }
        }

        return false;
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        Keyboard.enableRepeatEvents(false);
    }

    protected Slot getSlot(final int mouseX, final int mouseY) {
        final List<Slot> slots = this.getInventorySlots();
        for (final Slot slot : slots) {
            // isPointInRegion
            if (this.isPointInRegion(slot.xPos, slot.yPos, 16, 16, mouseX, mouseY)) {
                return slot;
            }
        }

        return null;
    }

    public abstract void drawBG(int offsetX, int offsetY, int mouseX, int mouseY);

    /**
     * Every click, drag, release and wheel notch the screen sees passes through here, which makes it the one
     * place that knows a mouse event is being dispatched - and the place a layout put off by
     * {@link #refreshLayout()} is caught up, in the same frame the mouse was read.
     */
    @Override
    public void handleMouseInput() throws IOException {
        this.handlingMouse = true;

        try {
            super.handleMouseInput();

            final int i = Mouse.getEventDWheel();
            if (i != 0 && isShiftKeyDown()) {
                final int x = Mouse.getEventX() * this.width / this.mc.displayWidth;
                final int y = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
                this.mouseWheelEvent(x, y, i / Math.abs(i));
            } else if (i != 0 && this.getScrollBar() != null) {
                this.getScrollBar().wheel(i);
            }
        } finally {
            this.handlingMouse = false;
            this.applyPendingLayout();
        }
    }

    protected void mouseWheelEvent(final int x, final int y, final int wheel) {
        final Slot slot = this.getSlot(x, y);
        if (slot instanceof SlotME) {
            final GridInventoryEntry entry = ((SlotME) slot).getEntry();
            if (entry != null) {
                ((AEBaseContainer) this.inventorySlots).setTargetStack(entry.getWhat());
                final InventoryAction direction = wheel > 0 ? InventoryAction.ROLL_DOWN : InventoryAction.ROLL_UP;
                final int times = Math.abs(wheel);
                final int inventorySize = this.getInventorySlots().size();
                for (int h = 0; h < times; h++) {
                    final PacketInventoryAction p = new PacketInventoryAction(direction, inventorySize, 0);
                    NetworkHandler.instance().sendToServer(p);
                }
            }
        }
        if (slot instanceof SlotFake || slot instanceof SlotDisconnected) {
            final ItemStack stack = slot.getStack();
            if (stack != ItemStack.EMPTY) {
                final InventoryAction direction;
                if (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)) {
                    direction = wheel > 0 ? InventoryAction.DOUBLE : InventoryAction.HALVE;
                } else {
                    direction = wheel > 0 ? InventoryAction.PLACE_SINGLE : InventoryAction.PICKUP_SINGLE;
                }

                // A disconnected slot belongs to a remote interface, so it is addressed by that interface's
                // id and its own index - not by a slot number in this container.
                final PacketInventoryAction p = slot instanceof SlotDisconnected disconnected
                        ? new PacketInventoryAction(direction, slot.getSlotIndex(), disconnected.getSlot().getId())
                        : new PacketInventoryAction(direction, slot.slotNumber, 0);
                NetworkHandler.instance().sendToServer(p);
            }
        }
    }

    protected boolean enableSpaceClicking() {
        return true;
    }

    public void bindTexture(final String base, final String file) {
        final ResourceLocation loc = new ResourceLocation(base, "textures/" + file);
        this.mc.getTextureManager().bindTexture(loc);
    }

    /**
     * Which cell of the three-wide, {@code rows}-tall list this screen draws is under the cursor, or -1.
     * Shared by the screens that lay their contents out that way rather than in slots.
     */
    public int getListSlotUnderMouse(final int mouseX, final int mouseY, final int rows) {
        final int xo = 9;
        final int yo = 19;

        final int column = (mouseX - this.guiLeft - xo) / 67;
        if (column > 2 || mouseX < this.guiLeft + xo) {
            return -1;
        }

        final int row = (mouseY - this.guiTop - yo) / 23;
        if (row > rows - 1 || mouseY < this.guiTop + yo) {
            return -1;
        }

        return (row * 3) + column + (this.getScrollBar().getCurrentScroll() * 3);
    }

    /**
     * Blending for the mod's sprite sheet, where each glyph sits in a mostly empty field. {@code drawRect}
     * switches blending off and {@link #drawItem} switches the alpha test off; with both gone that field
     * fills in black, so everything drawing a sprite sets this up for itself rather than inheriting it.
     */
    public static void enableSpriteBlending() {
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    public void drawItem(final int x, final int y, final ItemStack is) {
        this.zLevel = 100.0F;
        this.itemRender.zLevel = 100.0F;

        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableDepth();
        this.itemRender.renderItemAndEffectIntoGUI(is, x, y);
        GlStateManager.disableDepth();

        this.itemRender.zLevel = 0.0F;
        this.zLevel = 0.0F;
    }

    protected String getGuiDisplayName(final String in) {
        return this.hasCustomInventoryName() ? this.getInventoryName() : in;
    }

    private boolean hasCustomInventoryName() {
        if (this.inventorySlots instanceof AEBaseContainer) {
            return ((AEBaseContainer) this.inventorySlots).getCustomName() != null;
        }
        return false;
    }

    private String getInventoryName() {
        return ((AEBaseContainer) this.inventorySlots).getCustomName();
    }

    /**
     * This overrides the base-class method through some access transformer hackery...
     */
    @Override
    public void drawSlot(Slot s) {
        if (s instanceof SlotME) {

            try {
                this.zLevel = 100.0F;
                this.itemRender.zLevel = 100.0F;

                if (!this.isPowered()) {
                    drawRect(s.xPos, s.yPos, 16 + s.xPos, 16 + s.yPos, 0x66111111);
                }

                this.zLevel = 0.0F;
                this.itemRender.zLevel = 0.0F;

                // Annoying but easier than trying to splice into render item
                super.drawSlot(new Size1Slot((SlotME) s));

                this.stackSizeRenderer.renderStackSize(this.fontRenderer, ((SlotME) s).getEntry(), s.xPos, s.yPos);

            } catch (final Exception err) {
                AELog.warn("[AppEng] AE prevented crash while drawing slot: " + err);
            }

            return;
        } else {
            try {
                final ItemStack is = s.getStack();
                if (s instanceof AppEngSlot && (((AppEngSlot) s).renderIconWithItem() || is.isEmpty()) && (((AppEngSlot) s).shouldDisplay())) {
                    final AppEngSlot aes = (AppEngSlot) s;
                    if (aes.getIcon() >= 0) {
                        this.bindTexture("guis/states.png");

                        try {
                            final int uv_y = (int) Math.floor(aes.getIcon() / 16);
                            final int uv_x = aes.getIcon() - uv_y * 16;

                            GlStateManager.enableBlend();
                            GlStateManager.disableLighting();
                            GlStateManager.enableTexture2D();
                            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                            GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
                            final float par1 = aes.xPos;
                            final float par2 = aes.yPos;
                            final float par3 = uv_x * 16;
                            final float par4 = uv_y * 16;

                            final Tessellator tessellator = Tessellator.getInstance();
                            final BufferBuilder vb = tessellator.getBuffer();

                            vb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);

                            final float f1 = 0.00390625F;
                            final float f = 0.00390625F;
                            final float par6 = 16;
                            vb.pos(par1 + 0, par2 + par6, this.zLevel).tex((par3 + 0) * f, (par4 + par6) * f1).color(1.0f, 1.0f, 1.0f, aes.getOpacityOfIcon()).endVertex();
                            final float par5 = 16;
                            vb.pos(par1 + par5, par2 + par6, this.zLevel).tex((par3 + par5) * f, (par4 + par6) * f1).color(1.0f, 1.0f, 1.0f, aes.getOpacityOfIcon()).endVertex();
                            vb.pos(par1 + par5, par2 + 0, this.zLevel).tex((par3 + par5) * f, (par4 + 0) * f1).color(1.0f, 1.0f, 1.0f, aes.getOpacityOfIcon()).endVertex();
                            vb.pos(par1 + 0, par2 + 0, this.zLevel).tex((par3 + 0) * f, (par4 + 0) * f1).color(1.0f, 1.0f, 1.0f, aes.getOpacityOfIcon()).endVertex();
                            tessellator.draw();

                        } catch (final Exception err) {
                        }
                    }
                }

                if (!is.isEmpty() && s instanceof AppEngSlot) {
                    if (((AppEngSlot) s).getIsValid() == hasCalculatedValidness.NotAvailable) {
                        boolean isValid = s.isItemValid(is) || s instanceof SlotOutput || s instanceof AppEngCraftingSlot || s instanceof SlotDisabled || s instanceof SlotInaccessible || s instanceof SlotFake || s instanceof SlotRestrictedInput || s instanceof SlotDisconnected;
                        if (isValid && s instanceof SlotRestrictedInput) {
                            try {
                                isValid = ((SlotRestrictedInput) s).isValid(is, this.mc.world);
                            } catch (final Exception err) {
                                AELog.debug(err);
                            }
                        }
                        ((AppEngSlot) s).setIsValid(isValid ? hasCalculatedValidness.Valid : hasCalculatedValidness.Invalid);
                    }

                    if (((AppEngSlot) s).getIsValid() == hasCalculatedValidness.Invalid) {
                        this.zLevel = 100.0F;
                        this.itemRender.zLevel = 100.0F;

                        GlStateManager.disableLighting();
                        drawRect(s.xPos, s.yPos, 16 + s.xPos, 16 + s.yPos, 0x66ff6666);
                        GlStateManager.enableLighting();

                        this.zLevel = 0.0F;
                        this.itemRender.zLevel = 0.0F;
                    }
                }
                if (s instanceof SlotPlayerInv || s instanceof SlotPlayerHotBar) {
                    // A pattern held in the player's own inventory previews as its output like it does in
                    // any other screen: MixinGuiContainer draws it, one level down in super.drawSlot.
                    super.drawSlot(s);
                } else if (s instanceof AppEngSlot) {
                    AppEngSlot appEngSlot = ((AppEngSlot) s);
                    if (s.getStack().isEmpty()) {
                        super.drawSlot(s);
                        return;
                    }
                    appEngSlot.setDisplay(true);
                    appEngSlot.setReturnAsSingleStack(true);

                    this.zLevel = 100.0F;
                    this.itemRender.zLevel = 100.0F;

                    if (!this.isPowered()) {
                        drawRect(s.xPos, s.yPos, 16 + s.xPos, 16 + s.yPos, 0x66111111);
                    }

                    this.zLevel = 0.0F;
                    this.itemRender.zLevel = 0.0F;

                    boolean wasDragSplitting = this.dragSplitting;
                    this.dragSplitting = false; // to prevent the vanilla slot renderer from rendering the stack count during drag splitting, we're re-enabling it later

                    // Annoying but easier than trying to splice into render item
                    super.drawSlot(s);

                    ItemStack stackInSlot = ((AppEngSlot)s).getDisplayStack();
                    ItemStack stackUnderCursor = this.mc.player.inventory.getItemStack();

                    if (wasDragSplitting
                        && this.dragSplittingSlots.contains(s)
                        && this.dragSplittingSlots.size() > 1
                        && !stackUnderCursor.isEmpty()) {
                        if (Container.canAddItemToSlot(s, stackUnderCursor, true) && this.inventorySlots.canDragIntoSlot(s))
                        {
                            drawRect(s.xPos, s.yPos, s.xPos + 16, s.yPos + 16, -2130706433);

                            stackInSlot = stackUnderCursor.copy();
                            Container.computeStackSize(this.dragSplittingSlots, this.dragSplittingLimit, stackInSlot, s.getStack().isEmpty() ? 0 : s.getStack().getCount());
                            int k = Math.min(stackInSlot.getMaxStackSize(), s.getItemStackLimit(stackInSlot));

                            if (stackInSlot.getCount() > k)
                            {
                                stackInSlot.setCount(k);
                            }
                        }
                        else
                        {
                            this.dragSplittingSlots.remove(s);
                            this.updateDragSplitting();
                        }
                    }

                    this.dragSplitting = wasDragSplitting;
                    // Resolve, not fromItemStack: the latter reads a placeholder as the ordinary item it is -
                    // one WrappedGenericStack - so a slot holding a bucket of water drew "1" for "1000".
                    final GenericStack resolved = appEngSlot.resolveForDisplay(stackInSlot);
                    // SlotCraftingMatrix (the crafting terminal's actual grid) holds a real item already
                    // placed there, not a browsable network key - marking it craftable would be
                    // nonsensical. SlotFakePatternGrid (the pattern terminal's ingredient slots) is a
                    // placeholder for a key and keeps showing it.
                    final boolean craftable = resolved != null && !(s instanceof SlotCraftingMatrix)
                            && this.isDisplayedKeyCraftable(resolved.what());
                    this.stackSizeRenderer.renderStackSize(this.fontRenderer, this.displayedStackOf(s, resolved), craftable,
                            craftable && this.isDisplayedKeyFakeCraftable(resolved.what()), s.xPos, s.yPos);

                    // Over the item rather than under it: the veil the unpowered case draws first is only
                    // visible around what the slot holds, and a fluid covers all sixteen pixels of it.
                    if (this.isSlotIgnored(s)) {
                        GlStateManager.disableLighting();
                        GlStateManager.disableDepth();
                        drawRect(s.xPos, s.yPos, 16 + s.xPos, 16 + s.yPos, 0x66111111);
                        GlStateManager.enableDepth();
                        GlStateManager.enableLighting();
                    }

                    return;
                } else {
                    super.drawSlot(s);
                }

                return;
            } catch (final Exception err) {
                AELog.warn("[AppEng] AE prevented crash while drawing slot: " + err);
            }
        }
        // do the usual for non-ME Slots.
        super.drawSlot(s);
    }

    /**
     * What a slot draws as its amount, for a screen that counts something the slot itself does not hold.
     * The stack as it stands, for every screen that does not - which is all of them but one.
     */
    protected GenericStack displayedStackOf(final Slot s, final GenericStack resolved) {
        return resolved;
    }

    /**
     * The AE window frame is flat colour - a black outline, a light bevel, the panel, and a dark bevel - so
     * it can be drawn at any size instead of being stretched out of a fixed texture. Every screen whose size
     * follows its contents rather than a background image draws itself with this.
     * <p>
     * {@code drawRect} leaves its colour in {@code GlStateManager}, so reset it before drawing anything
     * textured after this.
     */
    /**
     * A window of any size, in the shape every window of the mod's already has. Nine pieces of
     * {@code guis/panel.png}, which is the corners, the edges and the fill of a real one - the Renamer's -
     * cut out and put in a square: drawing the border with rectangles instead came out with square corners
     * against every other window's rounded ones.
     */
    public static void drawPanel(final int x, final int y, final int width, final int height) {
        drawPanel(x, y, width, height, PANEL_EDGE_ALL);
    }

    /**
     * The same, with only some of its sides framed. A side left out of {@code edges} is drawn as fill
     * instead, so the panel reads as running on past that edge - which is how a window of more than one
     * rectangle is built: the band that continues is drawn second, without the edge they share, and its
     * fill covers the frame the first band drew there. The frame stays where the second band stops, and
     * that is the step.
     * <p>
     * A corner is only drawn as a corner where both of its sides are framed; otherwise the side that is
     * framed runs straight through it.
     */
    public static void drawPanel(final int x, final int y, final int width, final int height,
            final int edges) {
        enableSpriteBlending();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft().getTextureManager().bindTexture(PANEL);

        final int c = PANEL_CORNER;
        final int far = PANEL_TEXTURE - c;
        final int middleWidth = width - 2 * c;
        final int middleHeight = height - 2 * c;

        // An unframed side reads from the middle of the sheet, which is the fill.
        final int top = (edges & PANEL_EDGE_TOP) != 0 ? 0 : c;
        final int bottom = (edges & PANEL_EDGE_BOTTOM) != 0 ? far : c;
        final int left = (edges & PANEL_EDGE_LEFT) != 0 ? 0 : c;
        final int right = (edges & PANEL_EDGE_RIGHT) != 0 ? far : c;

        blitPanel(x, y, left, top, c, c);
        blitPanel(x + width - c, y, right, top, c, c);
        blitPanel(x, y + height - c, left, bottom, c, c);
        blitPanel(x + width - c, y + height - c, right, bottom, c, c);

        blitPanel(x + c, y, c, top, middleWidth, c);
        blitPanel(x + c, y + height - c, c, bottom, middleWidth, c);
        blitPanel(x, y + c, left, c, c, middleHeight);
        blitPanel(x + width - c, y + c, right, c, c, middleHeight);

        blitPanel(x + c, y + c, c, c, middleWidth, middleHeight);
    }

    /**
     * A window wider across the top than across the bottom - a crafting grid larger than the player's
     * inventory, over that inventory - as one shape rather than two that overlap.
     * <p>
     * Two bands. The upper one is full width. The lower one is drawn over it without the edge they share,
     * so its fill rubs out the frame the upper band drew where the window carries on, and what is left
     * standing beside it is the step. The lower band's own sides are framed from its first row, which is a
     * corner's worth above the step, so that much of its right side is rubbed out in turn - all but the
     * frame itself, which is what turns the corner and meets the step.
     *
     * @param stepHeight how far down the window steps in, measured from {@code y}
     * @param lowerWidth how wide it is below that; the same as {@code width} draws a plain rectangle
     */
    public static void drawSteppedPanel(final int x, final int y, final int width, final int height,
            final int stepHeight, final int lowerWidth) {
        if (lowerWidth >= width) {
            drawPanel(x, y, width, height);
            return;
        }

        final int c = PANEL_CORNER;

        drawPanel(x, y, width, stepHeight);
        drawPanel(x, y + stepHeight - c, lowerWidth, height - stepHeight + c,
                PANEL_EDGE_LEFT | PANEL_EDGE_RIGHT | PANEL_EDGE_BOTTOM);
        drawPanelFill(x + lowerWidth - c, y + stepHeight - c, c, c - PANEL_FRAME);

        drawInsideCorner(x + lowerWidth, y + stepHeight);
    }

    /**
     * The corner where the step turns back down, which the panel sheet has no piece for: it is the one
     * corner of a window that is concave, and every piece on the sheet is drawn for a convex one.
     * <p>
     * Copied pixel for pixel from where the Crafting Status window does the same thing in its own texture.
     * The shadow runs straight through the corner and only the outermost pixel is outlined, while the one
     * deepest inside stays fill - so the frame turns a pixel short of square rather than butting.
     *
     * @param x the column the frame's outline runs down, and {@code y} the row it runs along
     */
    private static void drawInsideCorner(final int x, final int y) {
        final int inner = PANEL_FRAME;

        drawRect(x - inner, y - inner, x, y, PANEL_SHADOW_COLOR);
        drawRect(x - inner, y - inner, x - inner + 1, y - inner + 1, PANEL_FILL_COLOR);
        drawRect(x - 1, y - 1, x, y, PANEL_OUTLINE_COLOR);

        // drawRect leaves whatever colour it painted with set, and a panel is drawn textured.
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Nothing but the panel's fill over an area. What a window built from more than one rectangle needs to
     * rub out the frame a band drew where the next one carries on - the bands themselves cannot, because a
     * band's own sides are framed from its first row down.
     */
    public static void drawPanelFill(final int x, final int y, final int width, final int height) {
        enableSpriteBlending();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft().getTextureManager().bindTexture(PANEL);

        blitPanel(x, y, PANEL_CORNER, PANEL_CORNER, width, height);
    }

    /** Repeats one piece of the panel sheet over an area, since an edge or the fill can be any length. */
    private static void blitPanel(final int x, final int y, final int u, final int v, final int width,
            final int height) {
        for (int dy = 0; dy < height; dy += PANEL_CORNER) {
            final int h = Math.min(PANEL_CORNER, height - dy);

            for (int dx = 0; dx < width; dx += PANEL_CORNER) {
                drawModalRectWithCustomSizedTexture(x + dx, y + dy, u, v, Math.min(PANEL_CORNER, width - dx),
                        h, PANEL_TEXTURE, PANEL_TEXTURE);
            }
        }
    }

    /**
     * One sunken slot well, in the vanilla colours. Takes the slot's own origin - where the item is drawn -
     * and puts the well the one pixel up and left that a slot sits in.
     */
    protected static void drawSlotWell(final int x, final int y) {
        drawRect(x - 1, y - 1, x + 17, y + 17, SLOT_SHADOW_COLOR);
        drawRect(x, y, x + 17, y + 17, PANEL_LIGHT_COLOR);
        drawRect(x, y, x + 16, y + 16, SLOT_FILL_COLOR);
        // drawRect leaves whatever colour it painted with set, and the next thing drawn is usually
        // textured. Cleaned up here rather than at each call site, one of which had already forgotten.
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * The same sunken well at any size, for a text field or a scrollbar on a screen that paints itself
     * rather than wearing a texture with the wells already drawn into it.
     */
    protected static void drawWell(final int x, final int y, final int width, final int height) {
        drawRect(x, y, x + width, y + height, PANEL_SHADOW_COLOR);
        drawRect(x + 1, y + 1, x + width, y + height, PANEL_LIGHT_COLOR);
        drawRect(x + 1, y + 1, x + width - 1, y + height - 1, SLOT_FILL_COLOR);
        // drawRect leaves whatever colour it painted with set, and the next thing drawn is usually
        // textured. Cleaned up here rather than at each call site, one of which had already forgotten.
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * The arrow that says what a screen turns into what, for a window that paints itself rather than
     * wearing a texture with the arrow already in it. Drawn rather than cut out of the pattern terminal's
     * texture, which would bring the panel around it along and show as a grey patch.
     * <p>
     * A shaft three rows deep and a head that tapers to its point one row at a time, at whatever size the
     * caller lays out for: the head is as long as the arrow is tall, halved, so it stays in proportion.
     */
    protected static void drawArrow(final int left, final int top, final int width, final int height) {
        final int middle = height / 2;
        final int head = middle + 1;
        final int shaft = width - head;

        for (int row = 0; row < height; row++) {
            final int taper = Math.abs(row - middle);
            final int y = top + row;

            if (taper <= 1) {
                drawRect(left, y, left + shaft, y + 1, ARROW_COLOR);
            }

            drawRect(left + shaft, y, left + width - taper, y + 1, ARROW_COLOR);
        }

        // drawRect leaves whatever colour it painted with set, and the next thing drawn is usually textured.
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * One sunken well for a text field, in the colours a slot uses. A screen drawn from a background image
     * has this painted into it; one that draws its own panel has to say where its fields are.
     */
    protected static void drawFieldWell(final int x, final int y, final int width, final int height) {
        drawRect(x, y, x + width, y + height, SLOT_SHADOW_COLOR);
        drawRect(x + 1, y + 1, x + width, y + height, PANEL_LIGHT_COLOR);
        drawRect(x + 1, y + 1, x + width - 1, y + height - 1, SLOT_FILL_COLOR);
        // drawRect leaves whatever colour it painted with set, and the next thing drawn is usually
        // textured. Cleaned up here rather than at each call site, one of which had already forgotten.
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    protected boolean isPowered() {
        return true;
    }

    public void bindTexture(final String file) {
        final ResourceLocation loc = new ResourceLocation(AppEng.MOD_ID, "textures/" + file);
        this.mc.getTextureManager().bindTexture(loc);
    }

    protected GuiScrollbar getScrollBar() {
        return this.myScrollBar;
    }

    protected void setScrollBar(final GuiScrollbar myScrollBar) {
        this.myScrollBar = myScrollBar;
    }

    protected List<InternalSlotME> getMeSlots() {
        return this.meSlots;
    }

    // TODO: remove this when refactoring slot rendering
    private void updateDragSplitting()
    {
        ItemStack itemstack = this.mc.player.inventory.getItemStack();

        if (!itemstack.isEmpty() && this.dragSplitting)
        {
            if (this.dragSplittingLimit == 2)
            {
                this.dragSplittingRemnant = itemstack.getMaxStackSize();
            }
            else
            {
                this.dragSplittingRemnant = itemstack.getCount();

                for (Slot slot : this.dragSplittingSlots)
                {
                    ItemStack itemstack1 = itemstack.copy();
                    ItemStack itemstack2 = slot.getStack();
                    int i = itemstack2.isEmpty() ? 0 : itemstack2.getCount();
                    Container.computeStackSize(this.dragSplittingSlots, this.dragSplittingLimit, itemstack1, i);
                    int j = Math.min(itemstack1.getMaxStackSize(), slot.getItemStackLimit(itemstack1));

                    if (itemstack1.getCount() > j)
                    {
                        itemstack1.setCount(j);
                    }

                    this.dragSplittingRemnant -= itemstack1.getCount() - i;
                }
            }
        }
    }

    @Override
    @Optional.Method(modid = "mousetweaks")
    public boolean MT_isMouseTweaksDisabled() {
        return false;
    }

    @Override
    @Optional.Method(modid = "mousetweaks")
    public boolean MT_isWheelTweakDisabled() {
        return true;
    }

    @Override
    @Optional.Method(modid = "mousetweaks")
    public Container MT_getContainer() {
        return this.inventorySlots;
    }

    @Override
    @Optional.Method(modid = "mousetweaks")
    public Slot MT_getSlotUnderMouse() {
        return getSlotUnderMouse();
    }

    @Override
    @Optional.Method(modid = "mousetweaks")
    public boolean MT_isCraftingOutput(Slot slot) {
        return slot instanceof SlotOutput || slot instanceof AppEngCraftingSlot;
    }

    @Override
    @Optional.Method(modid = "mousetweaks")
    public boolean MT_isIgnored(Slot slot) {
        return false;
    }

    @Override
    @Optional.Method(modid = "mousetweaks")
    public boolean MT_disableRMBDraggingFunctionality() {
       if (this.dragSplitting && this.dragSplittingButton == 1) {
           this.dragSplitting = false;
           // Don't ignoreMouseUp on slots that can't accept the item. (crafting output, ME slot, etc.)
           if (this.getSlotUnderMouse() != null && this.getSlotUnderMouse().isItemValid(this.mc.player.inventory.getItemStack())) {
               this.ignoreMouseUp = true;
           }
           return true;
       }
       return false;
    }
}
