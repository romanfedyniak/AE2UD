/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2013 - 2014, AlgorithmX2, All rights reserved.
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

package appeng.container;


import appeng.api.AEApi;
import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.behaviors.ContainerItemStrategy;
import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.implementations.guiobjects.IGuiItemObject;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.MEStorage;
import appeng.client.me.SlotME;
import appeng.container.guisync.GuiSync;
import appeng.container.guisync.SyncData;
import appeng.container.interfaces.IInventorySlotAware;
import appeng.container.slot.*;
import appeng.container.slot.SlotRestrictedInput.PlacableItemType;
import appeng.core.AELog;
import appeng.core.sync.AppEngPacket;
import appeng.core.sync.GuiBridge;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.PacketInventoryAction;
import appeng.core.sync.packets.PacketTargetItemStack;
import appeng.core.sync.packets.PacketValueConfig;
import appeng.helpers.IAmountTarget;
import appeng.helpers.ICustomNameObject;
import appeng.helpers.InventoryAction;
import appeng.helpers.SlotAmountTarget;
import appeng.me.helpers.PlayerSource;
import appeng.parts.AEBasePart;
import appeng.util.InventoryAdaptor;
import appeng.util.Platform;
import appeng.util.inv.AdaptorItemHandler;
import appeng.util.inv.GenericStackInv;
import appeng.util.inv.WrapperCursorItemHandler;
import appeng.util.inv.WrapperFilteredItemHandler;
import appeng.util.inv.filter.IAEItemFilter;
import baubles.api.BaublesApi;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.PlayerInvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.NotNull;


import javax.annotation.Nullable;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;


public abstract class AEBaseContainer extends Container {
    /** What the rename fields of the knife and the renamer let a player type. */
    public static final int MAX_NAME_LENGTH = 32;

    /** How far from a machine its screen stays usable, squared: vanilla's 8 blocks. */
    private static final double MAX_USE_DISTANCE_SQ = 64.0;

    private final InventoryPlayer invPlayer;
    private final IActionSource mySrc;
    private final HashSet<Integer> locked = new HashSet<>();
    private final TileEntity tileEntity;
    private final IPart part;
    protected final IGuiItemObject obj;
    private final HashMap<Integer, SyncData> syncData = new HashMap<>();
    private boolean isContainerValid = true;
    private String customName;
    private ContainerOpenContext openContext;
    private MEStorage cellInv;
    private IEnergySource powerSrc;
    private boolean sentCustomName;
    private int ticksSinceCheck = 900;
    private AEKey clientRequestedTargetItem = null;
    private int syncHeld;
    private boolean syncWanted;
    /** The item this screen is of and the slot it has to stay in, null for a screen of no item. */
    @Nullable
    private ItemStack hostItem;
    private int hostItemSlot;
    private boolean hostItemWorn;
    @SideOnly(Side.CLIENT)
    private GuiScreen screen;

    public AEBaseContainer(final InventoryPlayer ip, final TileEntity myTile, final IPart myPart) {
        this(ip, myTile, myPart, null);
    }

    public AEBaseContainer(final InventoryPlayer ip, final TileEntity myTile, final IPart myPart, final IGuiItemObject gio) {
        this.invPlayer = ip;
        this.tileEntity = myTile;
        this.part = myPart;
        this.obj = gio;
        this.mySrc = new PlayerSource(ip.player, this.getActionHost());
        this.prepareSync();
        this.watchHostItem();
    }

    protected IActionHost getActionHost() {
        if (this.obj instanceof IActionHost) {
            return (IActionHost) this.obj;
        }

        if (this.tileEntity instanceof IActionHost) {
            return (IActionHost) this.tileEntity;
        }

        if (this.part instanceof IActionHost) {
            return (IActionHost) this.part;
        }

        return null;
    }

    private void prepareSync() {
        for (final Field f : this.getClass().getFields()) {
            if (f.isAnnotationPresent(GuiSync.class)) {
                final GuiSync annotation = f.getAnnotation(GuiSync.class);
                if (this.syncData.containsKey(annotation.value())) {
                    AELog.warn("Channel already in use: " + annotation.value() + " for " + f.getName());
                } else {
                    this.syncData.put(annotation.value(), new SyncData(this, f, annotation));
                }
            }
        }
    }

    public AEBaseContainer(final InventoryPlayer ip, final Object anchor) {
        this.invPlayer = ip;
        this.tileEntity = anchor instanceof TileEntity ? (TileEntity) anchor : null;
        this.part = anchor instanceof IPart ? (IPart) anchor : null;
        this.obj = anchor instanceof IGuiItemObject ? (IGuiItemObject) anchor : null;

        if (this.tileEntity == null && this.part == null && this.obj == null) {
            throw new IllegalArgumentException("Must have a valid anchor, instead " + anchor + " in " + ip);
        }

        this.mySrc = new PlayerSource(ip.player, this.getActionHost());

        this.prepareSync();
        this.watchHostItem();
    }

    private void watchHostItem() {
        if (this.obj instanceof IInventorySlotAware) {
            final IInventorySlotAware where = (IInventorySlotAware) this.obj;
            this.watchHostItem(this.obj.getItemStack(), where.getInventorySlot(), where.isBaubleSlot());
        }
    }

    /**
     * Names the item this screen is of, for one opened without an {@link IInventorySlotAware} object.
     *
     * @param slot the player's inventory slot (their bauble slot if {@code worn}), below zero for the hand.
     */
    protected final void watchHostItem(final ItemStack item, final int slot, final boolean worn) {
        this.hostItem = item;
        this.hostItemSlot = slot;
        this.hostItemWorn = worn;
    }

    /**
     * Whether what this screen is of is still there: the machine in the world, the part on its bus, the item in
     * its slot. A screen that holds more than that (a network tool beside the machine) adds it here.
     */
    protected boolean isHostPresent() {
        if (this.tileEntity != null && !isInWorld(this.tileEntity)) {
            return false;
        }
        if (this.part instanceof AEBasePart) {
            final AEBasePart basePart = (AEBasePart) this.part;
            final IPartHost bus = basePart.getHost();
            if (bus == null || bus.getPart(basePart.getSide()) != basePart || !isInWorld(basePart.getTile())) {
                return false;
            }
        }
        return this.hostItem == null || this.isInSlot(this.hostItem, this.hostItemSlot, this.hostItemWorn);
    }

    /**
     * Asks {@link #isHostPresent} and closes the screen once the answer is no. A machine is taken down or an item
     * leaves its slot between two ticks, and what comes from the client in the rest of that tick still finds the
     * screen open over contents that went elsewhere: whatever moves items asks here first. The client's own
     * stacks are replaced with every update, so there the answer is always yes.
     */
    public final boolean verifyHost() {
        if (Platform.isClient() || this.isHostPresent()) {
            return true;
        }
        this.setValidContainer(false);
        return false;
    }

    private static boolean isInWorld(@Nullable final TileEntity tile) {
        if (tile == null || tile.isInvalid()) {
            return false;
        }
        final World world = tile.getWorld();
        return world != null && world.isBlockLoaded(tile.getPos()) && world.getTileEntity(tile.getPos()) == tile;
    }

    /**
     * Whether the stack a screen was opened with is still in its slot. Taken out by a split (dropped, pulled by a
     * pipe) it leaves the same object behind with nothing in it, so being that object is not enough. An exact
     * copy something put in its place gives way to it again, see {@link #mayRestoreHeld}.
     */
    protected final boolean isInSlot(final ItemStack item, final int slot, final boolean worn) {
        if (item.isEmpty()) {
            return false;
        }
        final InventoryPlayer inventory = this.getInventoryPlayer();
        final ItemStack current;
        if (worn) {
            current = BaublesApi.getBaublesHandler(inventory.player).getStackInSlot(slot);
        } else {
            current = slot < 0 ? inventory.getCurrentItem() : inventory.getStackInSlot(slot);
        }
        if (current == item) {
            return true;
        }
        if (current.isEmpty() || !mayRestoreHeld(inventory, item, current)) {
            return false;
        }
        if (worn) {
            BaublesApi.getBaublesHandler(inventory.player).setStackInSlot(slot, item);
        } else {
            inventory.setInventorySlotContents(slot < 0 ? inventory.currentItem : slot, item);
        }
        return true;
    }

    /**
     * The screen that draws this container. Another one (HEI's recipes, a pattern's view) may stand over it for a
     * while, and what the server sends for it in the meantime is sent once.
     */
    @Nullable
    @SideOnly(Side.CLIENT)
    public GuiScreen getScreen() {
        return this.screen;
    }

    @SideOnly(Side.CLIENT)
    public void setScreen(final GuiScreen screen) {
        this.screen = screen;
    }

    @Nullable
    public AEKey getTargetStack() {
        return this.clientRequestedTargetItem;
    }

    public void setTargetStack(@Nullable final AEKey stack) {
        // client doesn't need to re-send, makes for lower overhead rapid packets.
        if (Platform.isClient()) {
            if (stack == null && this.clientRequestedTargetItem == null) {
                return;
            }
            // AEKey carries no amount (unlike GenericStack, see CONTRACT.md §9.1), so a plain equals() is
            // already the size-insensitive identity check the old isSameType() was.
            if (stack != null && stack.equals(this.clientRequestedTargetItem)) {
                return;
            }

            NetworkHandler.instance().sendToServer(new PacketTargetItemStack(stack));
        }

        this.clientRequestedTargetItem = stack;
    }

    public IActionSource getActionSource() {
        return this.mySrc;
    }

    public void verifyPermissions(final SecurityPermissions security, final boolean requirePower) {
        if (Platform.isClient()) {
            return;
        }

        this.ticksSinceCheck++;
        if (this.ticksSinceCheck < 20) {
            return;
        }

        this.ticksSinceCheck = 0;
        this.setValidContainer(this.isValidContainer() && this.hasAccess(security, requirePower));
    }

    /**
     * Whether the player may do something on this container that needs a permission, power aside. For an
     * action asked for by a packet rather than by a slot, which cannot reach the check below.
     */
    public boolean isPermitted(final SecurityPermissions perm) {
        return this.hasAccess(perm, false);
    }

    protected boolean hasAccess(final SecurityPermissions perm, final boolean requirePower) {
        final IActionHost host = this.getActionHost();

        if (host != null) {
            final IGridNode gn = host.getActionableNode();
            if (gn != null) {
                final IGrid g = gn.getGrid();
                if (g != null) {
                    if (requirePower) {
                        final IEnergyGrid eg = g.getCache(IEnergyGrid.class);
                        if (!eg.isNetworkPowered()) {
                            return false;
                        }
                    }

                    final ISecurityGrid sg = g.getCache(ISecurityGrid.class);
                    return sg.hasPermission(this.getInventoryPlayer().player, perm);
                }
            }
        }

        return false;
    }

    /**
     * The player's main inventory as a recipe may take from it: no armour or off hand, and none of the slots this
     * screen locked - the item the screen is opened from among them.
     */
    public IItemHandler getPlayerIngredientInventory() {
        return new WrapperFilteredItemHandler(new PlayerMainInvWrapper(this.getInventoryPlayer()), new IAEItemFilter() {
            @Override
            public boolean allowExtract(final IItemHandler inv, final int slot, final int amount) {
                return !AEBaseContainer.this.locked.contains(slot);
            }

            @Override
            public boolean allowInsert(final IItemHandler inv, final int slot, final ItemStack stack) {
                return !AEBaseContainer.this.locked.contains(slot);
            }
        });
    }

    public void lockPlayerInventorySlot(final int idx) {
        this.locked.add(idx);
        for (int i = 0; i < this.inventorySlots.size(); i++) {
            final Slot s = this.inventorySlots.get(i);
            if ((s instanceof SlotPlayerInv || s instanceof SlotPlayerHotBar) && s.getSlotIndex() == idx) {
                final AppEngSlot disabled = new SlotDisabled(((AppEngSlot) s).getItemHandler(), idx, s.xPos, s.yPos);
                disabled.setPlayerSide();
                disabled.setContainer(this);
                disabled.slotNumber = s.slotNumber;
                this.inventorySlots.set(i, disabled);
            }
        }
    }

    /**
     * A name typed into a screen, as the server keeps it: what the text field allows (no formatting codes or
     * control characters, at most as long as the field), whatever the packet carried. Names end up in NBT that
     * is sent to everyone who sees the thing.
     */
    public static String typedName(final String raw) {
        final String allowed = ChatAllowedCharacters.filterAllowedCharacters(raw);
        return allowed.length() > MAX_NAME_LENGTH ? allowed.substring(0, MAX_NAME_LENGTH) : allowed;
    }

    /**
     * Whether the stack a screen was opened with may be put back into its slot, which now holds another
     * instance. Only over an exact copy (something swapped the instance), and only while the original is nowhere
     * else in the inventory: written back while it still sits in another slot, two slots would share one stack,
     * and whatever the slot held instead would be gone.
     */
    public static boolean mayRestoreHeld(final InventoryPlayer inv, final ItemStack original, final ItemStack current) {
        if (!ItemStack.areItemStacksEqual(original, current)) {
            return false;
        }
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            if (inv.getStackInSlot(i) == original) {
                return false;
            }
        }
        return inv.getItemStack() != original;
    }

    public Object getTarget() {
        if (this.tileEntity != null) {
            return this.tileEntity;
        }
        if (this.part != null) {
            return this.part;
        }
        return this.obj;
    }

    public InventoryPlayer getPlayerInv() {
        return this.getInventoryPlayer();
    }

    public TileEntity getTileEntity() {
        return this.tileEntity;
    }

    public final void updateFullProgressBar(final int idx, final long value) {
        if (this.syncData.containsKey(idx)) {
            this.syncData.get(idx).update(value);
            return;
        }

        this.updateProgressBar(idx, (int) value);
    }

    public void stringSync(final int idx, final String value) {
        if (this.syncData.containsKey(idx)) {
            this.syncData.get(idx).update(value);
        }
    }

    protected void bindPlayerInventory(final InventoryPlayer inventoryPlayer, final int offsetX, final int offsetY) {
        IItemHandler ih = new PlayerInvWrapper(inventoryPlayer);

        // bind player inventory
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 9; j++) {
                if (this.locked.contains(j + i * 9 + 9)) {
                    // Locked or not, it is still one of the player's own slots - guis that lay out the two
                    // sides differently line it up with its row by asking.
                    this.addSlotToContainer(new SlotDisabled(ih, j + i * 9 + 9, 8 + j * 18 + offsetX, offsetY + i * 18).setPlayerSide());
                } else {
                    this.addSlotToContainer(new SlotPlayerInv(ih, j + i * 9 + 9, 8 + j * 18 + offsetX, offsetY + i * 18));
                }
            }
        }

        // bind player hotbar
        for (int i = 0; i < 9; i++) {
            if (this.locked.contains(i)) {
                this.addSlotToContainer(new SlotDisabled(ih, i, 8 + i * 18 + offsetX, 58 + offsetY).setPlayerSide());
            } else {
                this.addSlotToContainer(new SlotPlayerHotBar(ih, i, 8 + i * 18 + offsetX, 58 + offsetY));
            }
        }
    }

    @Override
    protected Slot addSlotToContainer(final Slot newSlot) {
        if (newSlot instanceof AppEngSlot) {
            final AppEngSlot s = (AppEngSlot) newSlot;
            s.setContainer(this);
            return super.addSlotToContainer(newSlot);
        } else {
            throw new IllegalArgumentException("Invalid Slot [" + newSlot + "] for AE Container instead of AppEngSlot.");
        }
    }

    /**
     * Sends a packet to every player watching this container.
     */
    public void sendPacketToListeners(final AppEngPacket packet) {
        for (final IContainerListener listener : this.listeners) {
            if (listener instanceof EntityPlayerMP) {
                NetworkHandler.instance().sendTo(packet, (EntityPlayerMP) listener);
            }
        }
    }

    @Override
    public void detectAndSendChanges() {
        this.sendCustomName();

        if (Platform.isServer()) {
            this.verifyHost();

            for (final IContainerListener listener : this.listeners) {
                for (final SyncData sd : this.syncData.values()) {
                    sd.tick(listener);
                }
            }
        }

        super.detectAndSendChanges();
    }

    @Override
    public ItemStack transferStackInSlot(final EntityPlayer p, final int idx) {
        if (Platform.isClient() || !this.verifyHost()) {
            return ItemStack.EMPTY;
        }

        this.holdSync();
        try {
            return this.moveStackInSlot(p, idx);
        } finally {
            this.releaseSync();
        }
    }

    private ItemStack moveStackInSlot(final EntityPlayer p, final int idx) {
        final AppEngSlot clickSlot = (AppEngSlot) this.inventorySlots.get(idx); // require AE SLots!

        if (clickSlot instanceof SlotDisabled || clickSlot instanceof SlotInaccessible) {
            return ItemStack.EMPTY;
        }
        // Vanilla asks this before a shift-click; the region moves come here directly, and a slot's refusal (a
        // container the network conjured out of a fluid, a card still paying for patterns, a view cell without
        // BUILD, a filter) has to hold for them too.
        if (clickSlot == null || !clickSlot.canTakeStack(p)) {
            return ItemStack.EMPTY;
        }
        if (clickSlot.getHasStack()) {
            ItemStack tis = clickSlot.getStack();
  
            if (tis.isEmpty()) {
                return ItemStack.EMPTY;
            }
            
            final List<Slot> selectedSlots = new ArrayList<>();

            final boolean fromPlayerSide = clickSlot.isPlayerSide();

            /**
             * Gather a list of valid destinations.
             */
            if (fromPlayerSide) {
                tis = this.transferStackToContainer(tis);
            } else {
                // Taken out through the slot, never copied and written back: what the slot hands out is not
                // necessarily what it holds (an interface's storage row, a fluid shown as an item), and its
                // inventory may refuse to give some of it up.
                tis = this.takeForPlayer(clickSlot, tis.copy(), p);
                if (tis.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }

            if (!tis.isEmpty()) {
                for (final Object inventorySlot : this.inventorySlots) {
                    final AppEngSlot cs = (AppEngSlot) inventorySlot;

                    if (this.isValidQuickMoveDestination(cs, tis, fromPlayerSide)) {
                        selectedSlots.add(cs);
                    }
                }
            }

            /**
             * Handle Fake Slot Shift clicking.
             */
            if (selectedSlots.isEmpty() && fromPlayerSide) {
                if (!tis.isEmpty()) {
                    // target slots in the container...
                    for (final Object inventorySlot : this.inventorySlots) {
                        final AppEngSlot cs = (AppEngSlot) inventorySlot;
                        final ItemStack destination = cs.getStack();

                        if (!(cs.isPlayerSide()) && cs instanceof SlotFake
                                && this.isValidQuickMoveFilter(cs, tis)) {
                            if (Platform.itemComparisons().isSameItem(destination, tis)) {
                                break;
                            } else if (destination.isEmpty()) {
                                cs.putStack(tis.copy());
                                this.updateSlot(cs);
                                break;
                            }
                        }
                    }
                }
            }

            if (!tis.isEmpty()) {
                // find partials..
                for (final Slot d : selectedSlots) {
                    if (d instanceof SlotDisabled || d instanceof SlotME) {
                        continue;
                    }

                    if (d.isItemValid(tis)) {
                        if (d.getHasStack()) {
                            final ItemStack t = d.getStack().copy();

                            if (Platform.itemComparisons().isSameItem(tis, t)) // t.isItemEqual(tis))
                            {
                                if (d instanceof SlotRestrictedInput && ((SlotRestrictedInput) d).getPlaceableItemType() == PlacableItemType.ENCODED_PATTERN) {
                                    // Don't insert duplicate encoded patterns to interfaces. What the network
                                    // already took is gone from the stack, so the rest goes back where it was.
                                    this.settleSource(clickSlot, fromPlayerSide, tis, p);
                                    this.updateSlot(clickSlot);
                                    return ItemStack.EMPTY;
                                }

                                final int maxSize;
                                if (d instanceof SlotOversized slotOversized) {
                                    maxSize = slotOversized.getSlotStackLimit();
                                } else {
                                    maxSize = Math.min(tis.getMaxStackSize(), d.getSlotStackLimit());
                                }

                                int placeAble = maxSize - t.getCount();
                                if (placeAble <= 0) {
                                    continue;
                                }

                                if (tis.getCount() < placeAble) {
                                    placeAble = tis.getCount();
                                }

                                t.setCount(t.getCount() + placeAble);
                                tis.setCount(tis.getCount() - placeAble);

                                d.putStack(t);

                                if (tis.getCount() <= 0) {
                                    this.settleSource(clickSlot, fromPlayerSide, ItemStack.EMPTY, p);
                                    d.onSlotChanged();

                                    this.updateSlot(clickSlot);
                                    this.updateSlot(d);
                                    return ItemStack.EMPTY;
                                } else {
                                    this.updateSlot(d);
                                }
                            }
                        }
                    }
                }

                // any match..
                for (final Slot d : selectedSlots) {
                    if (d instanceof SlotDisabled || d instanceof SlotME) {
                        continue;
                    }

                    if (d.isItemValid(tis)) {
                        if (!d.getHasStack()) {
                            int maxSize = Math.min(tis.getMaxStackSize(), d.getSlotStackLimit());

                            final ItemStack tmp = tis.copy();
                            if (tmp.getCount() > maxSize) {
                                tmp.setCount(maxSize);
                            }

                            tis.setCount(tis.getCount() - tmp.getCount());
                            d.putStack(tmp);

                            if (tis.getCount() <= 0) {
                                this.settleSource(clickSlot, fromPlayerSide, ItemStack.EMPTY, p);
                                d.onSlotChanged();

                                this.updateSlot(clickSlot);
                                this.updateSlot(d);
                                return ItemStack.EMPTY;
                            } else {
                                this.updateSlot(d);
                                
                                if (d instanceof SlotRestrictedInput
                                        && ((SlotRestrictedInput) d).getPlaceableItemType() == PlacableItemType.ENCODED_PATTERN) {
                                    break; // Only insert one pattern when shift-clicking into interfaces
                                }
                            }
                        }
                    }
                }
            }

            this.settleSource(clickSlot, fromPlayerSide, tis, p);
        }

        this.updateSlot(clickSlot);
        return ItemStack.EMPTY;
    }

    /**
     * Takes as much of a container slot's stack as the player's side has room for, through the slot's own
     * extraction. Nothing is taken that has nowhere to go, so nothing has to be written back into the slot.
     */
    private ItemStack takeForPlayer(final AppEngSlot from, final ItemStack shown, final EntityPlayer p) {
        long room = 0;
        for (final Slot inventorySlot : this.inventorySlots) {
            final AppEngSlot d = (AppEngSlot) inventorySlot;
            if (d instanceof SlotDisabled || !this.isValidQuickMoveDestination(d, shown, false)) {
                continue;
            }
            final int maxSize = Math.min(shown.getMaxStackSize(), d.getSlotStackLimit());
            if (!d.getHasStack()) {
                room += maxSize;
            } else if (Platform.itemComparisons().isSameItem(shown, d.getStack())) {
                room += Math.max(0, maxSize - d.getStack().getCount());
            }
        }
        return takeFrom(from, (int) Math.min(room, shown.getCount()), p);
    }

    /** Up to {@code amount} out of a slot, in as many pulls as its inventory needs (one pull stops at a stack). */
    private static ItemStack takeFrom(final Slot from, final int amount, final EntityPlayer p) {
        ItemStack taken = ItemStack.EMPTY;
        while (taken.getCount() < amount) {
            final ItemStack part = from.decrStackSize(amount - taken.getCount());
            if (part.isEmpty()) {
                break;
            }
            if (taken.isEmpty()) {
                taken = part.copy();
            } else if (Platform.itemComparisons().isSameItem(taken, part)) {
                taken.grow(part.getCount());
            } else {
                giveBack(from, part, p);
                break;
            }
        }
        return taken;
    }

    /**
     * Where the source of a move stands afterwards. A player slot is simply set to what is left. A container
     * slot already gave up exactly what was taken out of it; anything that found no place after all goes back
     * into it, or to the player, never into the void.
     */
    private void settleSource(final AppEngSlot from, final boolean fromPlayerSide, final ItemStack rest,
            final EntityPlayer p) {
        if (fromPlayerSide) {
            from.putStack(rest.isEmpty() ? ItemStack.EMPTY : rest);
        } else if (!rest.isEmpty()) {
            giveBack(from, rest, p);
        }
    }

    private static void giveBack(final Slot from, final ItemStack rest, final EntityPlayer p) {
        ItemStack left = rest;
        if (from instanceof AppEngSlot slot) {
            left = slot.getItemHandler().insertItem(slot.getSlotIndex(), left, false);
        }
        if (!left.isEmpty()) {
            p.inventory.addItemStackToInventory(left);
        }
        if (!left.isEmpty()) {
            p.dropItem(left, false);
        }
    }

    /**
     * Whether a shift-click may move the given stack into the given slot. A destination stands on the far
     * side from where the click came, is neither a filter nor a crafting grid, and takes the stack.
     * <p/>
     * Mirrors upstream's {@code AEBaseMenu#isValidQuickMoveDestination}, down to the name, so that a
     * container with a reason to refuse a slot says so in one place rather than in two copies of the same
     * predicate.
     */
    protected boolean isValidQuickMoveDestination(final AppEngSlot s, final ItemStack i,
            final boolean fromPlayerSide) {
        return s.isPlayerSide() != fromPlayerSide
                && !(s instanceof SlotFake)
                && !(s instanceof SlotCraftingMatrix)
                && s.isItemValid(i);
    }

    /**
     * Whether a shift-click that found no real destination may be copied into the given filter slot.
     * <p/>
     * Not an upstream hook: upstream gates that fallback on nothing but the slot being a filter. A machine
     * that refuses a stack everywhere else has to be able to refuse it here too, or the stack lands in the
     * filter instead and the machine fetches it from the network by itself.
     */
    protected boolean isValidQuickMoveFilter(final AppEngSlot s, final ItemStack i) {
        return true;
    }

    @Override
    public final void updateProgressBar(final int idx, final int value) {
        if (this.syncData.containsKey(idx)) {
            this.syncData.get(idx).update((long) value);
        }
    }

    @Override
    public boolean canInteractWith(final EntityPlayer entityplayer) {
        if (this.isValidContainer()) {
            if (this.tileEntity instanceof IInventory) {
                return ((IInventory) this.tileEntity).isUsableByPlayer(entityplayer);
            }
            // As far as vanilla lets a chest be used. A machine's screen open from across the map is a wireless
            // terminal without the range, the power or the booster.
            final TileEntity where = this.tileEntity != null ? this.tileEntity
                    : this.part instanceof AEBasePart basePart ? basePart.getTile() : null;
            if (where != null) {
                return where.getWorld() == entityplayer.world && entityplayer.getDistanceSq(where.getPos().getX() + 0.5,
                        where.getPos().getY() + 0.5, where.getPos().getZ() + 0.5) <= MAX_USE_DISTANCE_SQ;
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean canDragIntoSlot(final Slot s) {
        return ((AppEngSlot) s).isDraggable();
    }

    /**
     * Whether a player may change what a slot holds right now. An ingredient dropped from HEI is placed without
     * passing through {@link #doAction}, so a container refusing clicks on a slot has to say so here as well.
     */
    public boolean canChangeSlot(final int slot) {
        return true;
    }

    public void doAction(final EntityPlayerMP player, final InventoryAction action, final int slot, final long id) {
        if (!this.verifyHost()) {
            return;
        }

        if (slot >= 0 && slot < this.inventorySlots.size()) {
            final Slot s = this.getSlot(slot);

            // The pattern terminal's preview is a crafting slot too, but over a grid of ghosts: crafting from it
            // would hand out the result of ingredients nobody paid for. Its screen never sends these.
            if (s instanceof SlotCraftingTerm && !(s instanceof SlotPatternTerm)) {
                switch (action) {
                    case CRAFT_SHIFT:
                    case CRAFT_ITEM:
                    case CRAFT_STACK:
                        ((SlotCraftingTerm) s).doClick(action, player);
                        this.updateHeld(player);
                    default:
                }
            }

            // Filling or emptying a held container against a stocked slot, rather than against the network.
            // Upstream does the same for any slot backed by a generic inventory; here it is what lets a
            // bucket be filled from an interface's fluid slot, which is otherwise unreachable - the slot
            // rightly refuses to hand the key over as an item.
            if (s instanceof SlotGenericStorage genericSlot
                    && (action == InventoryAction.FILL_ITEM || action == InventoryAction.EMPTY_ITEM)) {
                this.handleSlotContainerItemAction(player, genericSlot, action);
                return;
            }

            // Shift+right-click on a filled container sitting in the player's own inventory: pour it into
            // the network instead of just shift-transferring the container. See AEBaseGui#handleMouseClick.
            if ((s instanceof SlotPlayerInv || s instanceof SlotPlayerHotBar) && action == InventoryAction.SHIFT_EMPTY_ITEM) {
                this.emptySlotContainer(player, s, id != 0);
                return;
            }

            if (s instanceof SlotFake) {
                // A filter slot switched off by pulling a capacity card takes no clicks. This used to be
                // enforced inside AppEngSlot.putStack, where it also swallowed the server's own updates.
                if (!((SlotFake) s).isSlotEnabled()) {
                    return;
                }

                final ItemStack hand = player.inventory.getItemStack();

                if (this.adjustAmountElsewhere(s, action, hand)) {
                    return;
                }

                // A wrapped key carries its amount in NBT, not in the ItemStack's count - a placeholder is
                // always exactly one item and cannot stack. Every amount-changing case below works on
                // getCount(), so on a fluid they grew a number nothing reads while the configured amount
                // stayed put, and the slot ended up claiming a stack size the wrapper is not allowed to
                // have. Handled here instead, in the key type's own unit.
                final GenericStack wrapped = GenericStack.unwrapItemStack(s.getStack());
                if (wrapped != null && this.adjustWrappedAmount(s, wrapped, action, hand)) {
                    return;
                }

                switch (action) {
                    case PICKUP_OR_SET_DOWN:
                        if (hand.isEmpty()) {
                            s.putStack(ItemStack.EMPTY);
                        } else {
                            s.putStack(hand.copy());
                        }
                        break;
                    case PLACE_SINGLE:
                        if (!hand.isEmpty()) {
                            final ItemStack is = hand.copy();
                            is.setCount(1);
                            s.putStack(is);
                        } else {
                            final ItemStack is = s.getStack().copy();
                            // The slot's own ceiling, like SPLIT_OR_PLACE_SINGLE below. Eight times the
                            // item's stack size is not a limit this slot has: it let a stackable item reach
                            // 512 and stopped a bucket at 8.
                            is.setCount(this.oneMoreIn(s, is));
                            s.putStack(is);
                        }
                        break;
                    case PICKUP_SINGLE:
                        if (hand.isEmpty()) {
                            final ItemStack is = s.getStack().copy();
                            if (is.getCount() > 1)
                                is.shrink(1);
                            s.putStack(is);
                        }
                        break;
                    case SPLIT_OR_PLACE_SINGLE:
                        ItemStack is = s.getStack().copy();
                        if (!is.isEmpty()) {
                            if (hand.isEmpty()) {
                                is.setCount(Math.max(1, is.getCount() - 1));
                            } else if (hand.isItemEqual(is)) {
                                // Up to what the slot holds, not the item's own stack size: a config slot is
                                // a number rather than a stack, and this one stopped at 64 in a slot of 512.
                                is.setCount(this.oneMoreIn(s, is));
                            } else {
                                is = hand.copy();
                                is.setCount(1);
                            }
                            s.putStack(is);
                        } else if (!hand.isEmpty()) {
                            is = hand.copy();
                            is.setCount(1);
                            s.putStack(is);
                        }
                        break;
                    case HALVE:
                        if (s.getStack().getCount() > 1) {
                            ItemStack halved = s.getStack().copy();
                            halved.setCount(s.getStack().getCount() / 2);
                            s.putStack(halved);
                        }
                        break;
                    case DOUBLE:
                        ItemStack doubled = s.getStack().copy();
                        if (s.getStack().getCount() * 2 > 0) {
                            doubled.setCount(Math.min(s.getSlotStackLimit(), s.getStack().getCount() * 2));
                            s.putStack(doubled);
                        }
                        break;
                    case EMPTY_ITEM: {
                        // Set the filter to what the held item *contains* rather than to the item.
                        // Backported from upstream's InventoryAction.EMPTY_ITEM on fake slots; it is the
                        // only way to express a fluid or an addon's kind of content by hand, since a bucket
                        // dropped into a slot is otherwise just a bucket.
                        final GenericStack contained = ContainerItemStrategies.getContainedStack(hand);
                        if (contained != null) {
                            // Clicking the same contents again adds another helping, like clicking the same
                            // item again does.
                            final GenericStack current = GenericStack.unwrapItemStack(s.getStack());
                            final long already = current != null && current.what().equals(contained.what()) ? current.amount() : 0;
                            s.putStack(GenericStack.wrapInItemStack(contained.what(),
                                    Math.min(this.maxAmountIn(s, contained.what()), already + contained.amount())));
                        }
                        break;
                    }
                    case CREATIVE_DUPLICATE:
                    case MOVE_REGION:
                    case MOVE_REGION_TO_PLAYER:
                    case SHIFT_CLICK:
                    default:
                        break;
                }

                // A filter holds no items, whatever the client asks to move out of it.
                return;
            }

            if (action == InventoryAction.MOVE_REGION) {
                this.holdSync();
                try {
                    for (final Slot fr : this.regionOf(s)) {
                        this.transferStackInSlot(player, fr.slotNumber);
                    }
                } finally {
                    this.releaseSync();
                }
            }

            if (action == InventoryAction.MOVE_REGION_TO_PLAYER) {
                final InventoryAdaptor inv = InventoryAdaptor.getAdaptor(player);

                for (final Slot fr : this.regionOf(s)) {
                    // What a click could not take, a move does not take either: a locked tool, a hidden slot.
                    if (fr instanceof SlotDisabled || fr instanceof SlotInaccessible || !fr.canTakeStack(player)) {
                        continue;
                    }
                    // Whatever the player has no room for stays where it is, which is where they can see
                    // it - and the button beside this one is how the rest goes to the network. Taken out
                    // through the slot, so it is the slot's inventory that gives the items up.
                    final ItemStack shown = fr.getStack();
                    if (shown.isEmpty()) {
                        continue;
                    }
                    final int fits = shown.getCount() - inv.simulateAdd(shown.copy()).getCount();
                    if (fits > 0) {
                        final ItemStack rest = inv.addItems(takeFrom(fr, fits, player));
                        if (!rest.isEmpty()) {
                            giveBack(fr, rest, player);
                        }
                    }
                }
            }

            return;
        }

        // Filling or emptying a held container against the network. Handled before the item-only switch
        // below, because these are the two actions whose whole point is a key type the player's inventory
        // cannot hold directly.
        if (action == InventoryAction.FILL_ITEM || action == InventoryAction.EMPTY_ITEM) {
            this.handleContainerItemAction(player, action, id != 0);
            return;
        }

        // Get the targeted key. AEKey carries no amount, so `slotItemKey` is identity only, exactly as the
        // pinned AEBaseContainer#getTargetStack() javadoc says ("only identity + display were ever read").
        // The whole switch below is inherently item-only (it moves stacks into/out of the player's vanilla
        // inventory, which cannot hold anything else), matching what the pre-migration code already did for
        // every one of these actions -- mirrors upstream MEStorageMenu#handleNetworkInteraction's own
        // `if (!(clickedKey instanceof AEItemKey clickedItem)) return;` guard for the identical action set.
        final AEKey slotItem = this.clientRequestedTargetItem;
        final AEItemKey slotItemKey = slotItem instanceof AEItemKey ? (AEItemKey) slotItem : null;

        switch (action) {
            case SHIFT_CLICK:
                if (this.getPowerSource() == null || this.getCellInventory() == null) {
                    return;
                }

                if (slotItemKey != null) {
                    final InventoryAdaptor adp = InventoryAdaptor.getAdaptor(player);
                    ItemStack myItem = slotItemKey.toStack(slotItemKey.getMaxStackSize());
                    myItem = adp.simulateAdd(myItem);

                    final long toExtract = slotItemKey.getMaxStackSize() - myItem.getCount();

                    final long extracted = Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), slotItemKey, toExtract, this.getActionSource());
                    if (extracted > 0) {
                        this.giveBack(player, adp.addItems(slotItemKey.toStack((int) extracted)));
                    }
                }
                break;
            case ROLL_DOWN:
                if (this.getPowerSource() == null || this.getCellInventory() == null) {
                    return;
                }

                final ItemStack isg = player.inventory.getItemStack();

                if (!isg.isEmpty()) {
                    final AEItemKey what = AEItemKey.of(isg);

                    final long inserted = Platform.poweredInsert(this.getPowerSource(), this.getCellInventory(), what, 1, this.getActionSource());
                    if (inserted > 0) {
                        final InventoryAdaptor ia = new AdaptorItemHandler(new WrapperCursorItemHandler(player.inventory));

                        // Take the 1 unit we just committed to the network off the cursor. removeItems()
                        // returns what it actually removed (not a "failure"): an empty result here means the
                        // cursor could not actually give up 1 unit after all, so the insert is rolled back.
                        final ItemStack removed = ia.removeItems(1, what.getReadOnlyStack(), null);
                        if (removed.isEmpty()) {
                            this.getCellInventory().extract(what, 1, Actionable.MODULATE, this.getActionSource());
                        }

                        this.updateHeld(player);
                    }
                }

                break;
            case ROLL_UP:
            case PICKUP_SINGLE:
                if (this.getPowerSource() == null || this.getCellInventory() == null) {
                    return;
                }

                if (slotItemKey != null) {
                    boolean canLift = true;
                    final ItemStack item = player.inventory.getItemStack();

                    if (!item.isEmpty()) {
                        if (item.getCount() >= item.getMaxStackSize()) {
                            canLift = false;
                        }
                        if (!slotItemKey.matches(item)) {
                            canLift = false;
                        }
                    }

                    if (canLift) {
                        final long extracted = Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), slotItemKey, 1, this.getActionSource());
                        if (extracted > 0) {
                            final InventoryAdaptor ia = new AdaptorItemHandler(new WrapperCursorItemHandler(player.inventory));

                            final ItemStack fail = ia.addItems(slotItemKey.toStack((int) extracted));
                            if (!fail.isEmpty()) {
                                this.getCellInventory().insert(slotItemKey, extracted, Actionable.MODULATE, this.getActionSource());
                            }

                            this.updateHeld(player);
                        }
                    }
                }
                break;
            case PICKUP_OR_SET_DOWN:
                if (this.getPowerSource() == null || this.getCellInventory() == null) {
                    return;
                }

                if (player.inventory.getItemStack().isEmpty()) {
                    if (slotItemKey != null) {
                        final long extracted = Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), slotItemKey, slotItemKey.getMaxStackSize(), this.getActionSource());
                        if (extracted > 0) {
                            player.inventory.setItemStack(slotItemKey.toStack((int) extracted));
                        } else {
                            player.inventory.setItemStack(ItemStack.EMPTY);
                        }
                        this.updateHeld(player);
                    }
                } else {
                    final ItemStack held = player.inventory.getItemStack();
                    final AEItemKey what = AEItemKey.of(held);
                    final long inserted = Platform.poweredInsert(this.getPowerSource(), this.getCellInventory(), what, held.getCount(), this.getActionSource());
                    final long remaining = held.getCount() - inserted;
                    if (remaining > 0) {
                        player.inventory.setItemStack(what.toStack((int) remaining));
                    } else {
                        player.inventory.setItemStack(ItemStack.EMPTY);
                    }
                    this.updateHeld(player);
                }

                break;
            case SPLIT_OR_PLACE_SINGLE:
                if (this.getPowerSource() == null || this.getCellInventory() == null) {
                    return;
                }

                if (player.inventory.getItemStack().isEmpty()) {
                    if (slotItemKey != null) {
                        final long maxSize = slotItemKey.getMaxStackSize();
                        final long simulated = this.getCellInventory().extract(slotItemKey, maxSize, Actionable.SIMULATE, this.getActionSource());

                        long extracted = 0;
                        if (simulated > 0) {
                            final long half = (Math.min(maxSize, simulated) + 1) >> 1;
                            extracted = Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), slotItemKey, half, this.getActionSource());
                        }

                        if (extracted > 0) {
                            player.inventory.setItemStack(slotItemKey.toStack((int) extracted));
                        } else {
                            player.inventory.setItemStack(ItemStack.EMPTY);
                        }
                        this.updateHeld(player);
                    }
                } else {
                    final AEItemKey what = AEItemKey.of(player.inventory.getItemStack());
                    final long inserted = Platform.poweredInsert(this.getPowerSource(), this.getCellInventory(), what, 1, this.getActionSource());
                    if (inserted > 0) {
                        final ItemStack is = player.inventory.getItemStack();
                        is.setCount(is.getCount() - 1);
                        if (is.getCount() <= 0) {
                            player.inventory.setItemStack(ItemStack.EMPTY);
                        }
                        this.updateHeld(player);
                    }
                }

                break;
            case CREATIVE_DUPLICATE:
                if (player.capabilities.isCreativeMode && slotItemKey != null) {
                    player.inventory.setItemStack(slotItemKey.toStack(slotItemKey.getMaxStackSize()));
                    this.updateHeld(player);
                }
                break;
            case MOVE_REGION:

                if (this.getPowerSource() == null || this.getCellInventory() == null) {
                    return;
                }

                if (slotItemKey != null) {
                    final int playerInv = 9 * 4;
                    for (int slotNum = 0; slotNum < playerInv; slotNum++) {
                        final InventoryAdaptor adp = InventoryAdaptor.getAdaptor(player);
                        ItemStack myItem = slotItemKey.toStack(slotItemKey.getMaxStackSize());
                        myItem = adp.simulateAdd(myItem);

                        final long toExtract = slotItemKey.getMaxStackSize() - myItem.getCount();

                        final long extracted = Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), slotItemKey, toExtract, this.getActionSource());
                        if (extracted > 0) {
                            this.giveBack(player, adp.addItems(slotItemKey.toStack((int) extracted)));
                        } else {
                            return;
                        }
                    }
                }

                break;
            default:
                break;
        }
    }

    /** What was taken out of the network for the player's inventory but did not fit there goes back in. */
    private void giveBack(final EntityPlayerMP player, final ItemStack left) {
        if (left.isEmpty()) {
            return;
        }
        final long inserted = Platform.poweredInsert(this.getPowerSource(), this.getCellInventory(), AEItemKey.of(left),
                left.getCount(), this.getActionSource());
        if (inserted < left.getCount()) {
            final ItemStack rest = left.copy();
            rest.setCount(left.getCount() - (int) inserted);
            player.dropItem(rest, false);
        }
    }

    /**
     * A fake slot need not stand for anything in itself: a level emitter's filter names what the emitter
     * watches, and the amount on it is a threshold kept on the emitter. A container that has such a slot
     * steps that number here instead of letting the ordinary path step the slot's own.
     *
     * @return true if the action was consumed here; false where the slot is what it looks like.
     */
    protected boolean adjustAmountElsewhere(final Slot s, final InventoryAction action, final ItemStack hand) {
        return false;
    }

    /**
     * Applies an amount-changing fake-slot action to a wrapped key, stepping by the key type's own unit - a
     * bucket per notch for fluids, since a millibucket per notch would mean a thousand notches to fill one.
     * Ctrl (halve/double) is what reaches the amounts in between, which is how the 40mB of a processing
     * recipe gets configured.
     *
     * @return true if the action was consumed here; false to let the ordinary item path run, which is what
     *         happens when the player is placing a different key rather than adjusting this one.
     */
    private boolean adjustWrappedAmount(final Slot s, final GenericStack current, final InventoryAction action,
            final ItemStack hand) {
        if (!hand.isEmpty() && action != InventoryAction.HALVE && action != InventoryAction.DOUBLE) {
            // Holding something means the player is placing a different key, not tuning this one.
            return false;
        }

        final long adjusted = adjustAmount(current.amount(), current.what().getAmountPerUnit(), action, 1);
        if (adjusted < 0) {
            return false;
        }

        s.putStack(GenericStack.wrapInItemStack(current.what(), Math.min(this.maxAmountIn(s, current.what()), adjusted)));
        return true;
    }

    /**
     * Steps a wrapped key's amount for one of the amount-changing slot actions, in the key type's own unit -
     * a bucket per notch for fluids, since a millibucket per notch would be a thousand notches to fill one.
     * Ctrl (halve/double) is what reaches the amounts in between.
     * <p>
     * Shared because the interface configuration terminal carries its own copy of the fake-slot actions,
     * working on {@code ItemStack} counts, and a wrapped key has no count to work on - it is always exactly
     * one item whatever amount it stands for.
     *
     * @param floor the lowest amount to step down to. A fake slot stops at one, because zero would mean
     *              clearing a filter the player never asked to clear; a threshold kept elsewhere has no
     *              such reading and goes to zero, which for a level emitter is its usual setting.
     * @return the new amount, or -1 if this action does not change one.
     */
    public static long adjustAmount(final long current, final int amountPerUnit, final InventoryAction action,
            final long floor) {
        final long unit = Math.max(1, amountPerUnit);
        long amount = current;

        switch (action) {
            case PLACE_SINGLE:
                // To the next whole unit, not one unit further along. Scrolling up from a hand-tuned 1mB
                // should read 1B, not 1001mB.
                amount = (amount / unit + 1) * unit;
                break;
            case PICKUP_SINGLE:
            case SPLIT_OR_PLACE_SINGLE:
                // Down to the previous whole unit, so an off-grid amount snaps back onto it first.
                amount = amount % unit == 0 ? amount - unit : amount / unit * unit;
                break;
            case HALVE:
                amount /= 2;
                break;
            case DOUBLE:
                // Guard the overflow the item path gets for free from its stack limit.
                amount = amount > Long.MAX_VALUE / 2 ? Long.MAX_VALUE : amount * 2;
                break;
            default:
                return -1;
        }

        // A single base unit rather than a whole unit, because a pattern may legitimately ask for less
        // than a bucket.
        return Math.max(floor, amount);
    }

    /** One more of a filter's item, up to what the slot holds and to what an ItemStack can count. */
    private int oneMoreIn(final Slot s, final ItemStack is) {
        return (int) Math.min(Integer.MAX_VALUE, Math.min(this.maxAmountIn(s, AEItemKey.of(is)), is.getCount() + 1L));
    }

    /**
     * Every slot the given one stands for: a click on one cell of the crafting grid means the whole grid.
     * A terminal's result slot is a subclass of nothing here, but it is excluded by name, because emptying
     * a grid must not also take the thing the grid is currently making.
     */
    private List<Slot> regionOf(final Slot s) {
        final List<Slot> region = new ArrayList<>();

        for (final Slot j : this.inventorySlots) {
            if (j != null && j.getClass() == s.getClass() && !(j instanceof SlotCraftingTerm)) {
                region.add(j);
            }
        }

        return region;
    }

    /**
     * Fills the held container from one slot of a generic inventory, or empties it into that slot. The
     * network is not involved: this moves what the slot itself is holding, which is what makes an
     * interface's stock reachable by hand.
     */
    private void handleSlotContainerItemAction(final EntityPlayerMP player, final SlotGenericStorage slot,
            final InventoryAction action) {
        final ItemStack held = player.inventory.getItemStack();
        if (held.isEmpty()) {
            return;
        }

        final GenericStackInv inv = slot.getGenericInv();
        final int index = slot.getGenericSlot();

        if (action == InventoryAction.FILL_ITEM) {
            final AEKey what = inv.getKey(index);
            if (!ContainerItemStrategies.isKeySupported(what)) {
                return;
            }

            final ContainerItemStrategy.Context ctx = ContainerItemStrategies.openContext(held, what.getType());
            if (ctx == null) {
                return;
            }

            final long room = ctx.insert(what, Long.MAX_VALUE, Actionable.SIMULATE);
            final long available = inv.extract(index, what, room, Actionable.SIMULATE);
            if (available <= 0) {
                return;
            }

            final long moved = ctx.insert(what, available, Actionable.MODULATE);
            if (moved > 0) {
                inv.extract(index, what, moved, Actionable.MODULATE);
                this.settleStackResult(player, held, ctx.getContainer(), 1,
                        result -> {
                            player.inventory.setItemStack(result);
                            this.updateHeld(player);
                        });
            }
            return;
        }

        final ContainerItemStrategy.Context ctx = ContainerItemStrategies.openContext(held, null);
        if (ctx == null) {
            return;
        }

        final GenericStack content = ctx.getExtractableContent();
        if (content == null) {
            return;
        }

        final AEKey what = content.what();
        final long drainable = content.amount();
        final long room = inv.insert(index, what, drainable, Actionable.SIMULATE);
        if (room <= 0) {
            return;
        }

        final long drained = ctx.extract(what, room, Actionable.MODULATE);
        if (drained > 0) {
            inv.insert(index, what, drained, Actionable.MODULATE);
            this.settleStackResult(player, held, ctx.getContainer(), 1,
                    result -> {
                        player.inventory.setItemStack(result);
                        this.updateHeld(player);
                    });
        }
    }

    /**
     * The ceiling for an amount typed into a fake slot, in the key's own units.
     * <p>
     * A slot's stack limit is expressed in items - it is what an {@code IItemHandler} reports. Two answers
     * mean "no ceiling" rather than a number: a limit of one, which is what a filter slot reports because it
     * holds an identity, and {@link Integer#MAX_VALUE}, which {@code OptionalSlotFake} reports because a
     * pattern's output is a quantity the recipe chooses, not something the slot bounds. Scaling either into
     * the key's units would turn "unbounded" into a large but arbitrary number.
     */
    /**
     * What a middle click on one of this container's fake slots types into: the slot itself, unless the
     * screen says otherwise. A level emitter's filter slot stands for the threshold it watches for rather
     * than for anything in the slot, so it answers with that instead.
     *
     * @return null where there is nothing to set - an empty slot, for a screen whose slots hold their own
     *         amounts.
     */
    /**
     * Which screen opens this container, so a flow that leaves it - typing an amount, for one - can send the
     * player back afterwards. Looked up by class, which finds every screen of the mod itself; an addon whose
     * screen is a {@link appeng.core.sync.GuiWrapper} bridge answers with that bridge instead, because no
     * lookup by class can find one.
     */
    @Nullable
    public GuiBridge getOriginGui() {
        return GuiBridge.openerOf(this.getClass());
    }

    @Nullable
    public IAmountTarget amountTargetFor(final GuiBridge origin, final int slot) {
        final Slot s = this.inventorySlots.get(slot);
        final GenericStack current = GenericStack.resolveItemStack(s.getStack());

        if (current == null) {
            return null;
        }

        return new SlotAmountTarget(origin, slot, current.what(), current.amount(),
                this.maxAmountIn(s, current.what()));
    }

    public long maxAmountIn(final Slot s, final AEKey what) {
        final int slotLimit = s.getSlotStackLimit();
        if (slotLimit <= 1 || slotLimit == Integer.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return Platform.scaleAmountFromItems(slotLimit, what);
    }

    /**
     * Fills the held container from the network, or empties it into the network, through the
     * {@link ContainerItemStrategy} registered for the key type involved. A click moves as much as the
     * container itself takes or gives - a bucketful for a bucket, a tankful for a tank.
     * <p>
     * Replaces the three near-identical copies of this dance that lived in the fluid-only containers. Nothing
     * here mentions fluids: a key type that registers a strategy gets the interaction for free.
     */
    private void handleContainerItemAction(final EntityPlayerMP player, final InventoryAction action, final boolean wholeStack) {
        if (this.getPowerSource() == null || this.getCellInventory() == null) {
            return;
        }

        final ItemStack held = player.inventory.getItemStack();

        if (action == InventoryAction.FILL_ITEM) {
            final AEKey what = this.clientRequestedTargetItem;
            if (!ContainerItemStrategies.isKeySupported(what)) {
                return;
            }

            if (held.isEmpty()) {
                this.fillBorrowedContainer(player, what);
            } else {
                this.fillHeldContainer(player, held, what, wholeStack);
            }
        } else if (!held.isEmpty()) {
            this.emptyHeldContainer(player, held, wholeStack);
        }
    }

    /**
     * Clicking a key with an empty hand: borrow an empty container from the network, fill it, and hand it over -
     * putting it straight back if this key turned out not to fit in it after all. Saves the player fetching a
     * bucket first, which is the whole point of the interaction.
     */
    private void fillBorrowedContainer(final EntityPlayerMP player, final AEKey what) {
        final ItemStack container = ContainerItemStrategies.getEmptyContainerFor(what);
        if (container.isEmpty()) {
            return;
        }

        final AEItemKey containerKey = AEItemKey.of(container);
        if (containerKey == null) {
            return;
        }

        // Unpowered on purpose: the container is a loan, not a withdrawal, and charging for it would mean
        // charging again when it goes back. Upstream makes the same call.
        if (this.getCellInventory().extract(containerKey, 1, Actionable.MODULATE, this.getActionSource()) < 1) {
            return;
        }

        final ItemStack filled = this.fillOneContainer(container, what, false);
        if (filled.isEmpty()) {
            // A network that only gives (a read-only bus) does not take the loan back.
            if (this.getCellInventory().insert(containerKey, 1, Actionable.MODULATE, this.getActionSource()) < 1
                    && !player.inventory.addItemStackToInventory(container)) {
                player.dropItem(container, false);
            }
        } else {
            // The cursor was empty (that is what got us into this branch), so this cannot displace anything.
            player.inventory.setItemStack(filled);
            this.updateHeld(player);
        }
    }

    /**
     * @param wholeStack fill every container held, one at a time, instead of just the first.
     */
    private void fillHeldContainer(final EntityPlayerMP player, final ItemStack held, final AEKey what, final boolean wholeStack) {
        final int iterations = wholeStack ? held.getCount() : 1;
        ItemStack resultTemplate = ItemStack.EMPTY;
        int processed = 0;

        for (int i = 0; i < iterations; i++) {
            final ItemStack filled = this.fillOneContainer(held, what, i > 0);
            if (filled.isEmpty()) {
                break;
            }
            resultTemplate = filled;
            processed++;
        }

        this.settleStackResult(player, held, resultTemplate, processed,
                result -> {
                    player.inventory.setItemStack(result);
                    this.updateHeld(player);
                });
    }

    /**
     * @param requireFull do nothing unless the container can be filled to the brim. A stack of containers has
     *                    to come out even, since {@link #settleStackResult} multiplies one result by how many
     *                    were processed; the remainder stays in the network rather than half-filling one.
     * @return the container after being filled, or {@link ItemStack#EMPTY} if nothing was moved. Does not
     * touch {@code held} or the cursor - the caller decides where the result and any leftover end up.
     */
    private ItemStack fillOneContainer(final ItemStack held, final AEKey what, final boolean requireFull) {
        final ContainerItemStrategy.Context ctx = ContainerItemStrategies.openContext(held, what.getType());
        if (ctx == null) {
            return ItemStack.EMPTY;
        }

        // Room in the container first: asking the network for what we cannot hold would charge power for
        // nothing.
        final long room = ctx.insert(what, Long.MAX_VALUE, Actionable.SIMULATE);
        if (room <= 0) {
            return ItemStack.EMPTY;
        }

        final long available = Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), what, room,
                this.getActionSource(), Actionable.SIMULATE);
        if (available <= 0 || (requireFull && available < room)) {
            return ItemStack.EMPTY;
        }

        final long extracted = Platform.poweredExtraction(this.getPowerSource(), this.getCellInventory(), what,
                available, this.getActionSource());
        if (extracted <= 0) {
            return ItemStack.EMPTY;
        }

        final long inserted = ctx.insert(what, extracted, Actionable.MODULATE);
        if (inserted < extracted) {
            // Put back whatever the container refused rather than voiding it, the same leniency the
            // import strategies use.
            this.getCellInventory().insert(what, extracted - inserted, Actionable.MODULATE, this.getActionSource());
        }

        if (inserted <= 0) {
            return ItemStack.EMPTY;
        }

        return ctx.getContainer();
    }

    /**
     * Drains everything {@code ctx} will give up into the network.
     *
     * @param requireFull do nothing unless the network takes all of it, for the same reason
     *                    {@link #fillOneContainer} has the flag: a stack of containers has to come out even.
     * @return true if anything was actually moved.
     */
    private boolean drainContainer(final ContainerItemStrategy.Context ctx, final boolean requireFull) {
        final GenericStack content = ctx.getExtractableContent();
        if (content == null) {
            return false;
        }

        final AEKey what = content.what();
        // What the container will part with, which is what getExtractableContent already answers.
        final long drainable = content.amount();
        if (drainable <= 0) {
            return false;
        }

        final long storable = Platform.poweredInsert(this.getPowerSource(), this.getCellInventory(), what, drainable,
                this.getActionSource(), Actionable.SIMULATE);
        if (storable <= 0 || (requireFull && storable < drainable)) {
            return false;
        }

        final long drained = ctx.extract(what, storable, Actionable.MODULATE);
        if (drained <= 0) {
            return false;
        }

        final long inserted = Platform.poweredInsert(this.getPowerSource(), this.getCellInventory(), what, drained,
                this.getActionSource());
        if (inserted < drained) {
            // The network took less than the simulation promised; hand the rest back to the container.
            ctx.insert(what, drained - inserted, Actionable.MODULATE);
        }

        return true;
    }

    /**
     * @param wholeStack drain every container held, one at a time, instead of just the first.
     */
    private void emptyHeldContainer(final EntityPlayerMP player, final ItemStack held, final boolean wholeStack) {
        final int iterations = wholeStack ? held.getCount() : 1;
        ItemStack resultTemplate = ItemStack.EMPTY;
        int processed = 0;

        for (int i = 0; i < iterations; i++) {
            // No key type asked for: the container decides what comes out of it. held itself is never
            // mutated here - drainContainer only touches the network - so reopening it every iteration is
            // just re-reading the same size-one sample, matching openContext's own contract.
            final ContainerItemStrategy.Context ctx = ContainerItemStrategies.openContext(held, null);
            if (ctx == null || !this.drainContainer(ctx, i > 0)) {
                break;
            }
            resultTemplate = ctx.getContainer();
            processed++;
        }

        this.settleStackResult(player, held, resultTemplate, processed,
                result -> {
                    player.inventory.setItemStack(result);
                    this.updateHeld(player);
                });
    }

    /**
     * Shift+right-click on a filled container sitting in the player's own inventory: the slot-based
     * counterpart to {@link #emptyHeldContainer}, invoked from {@link #doAction} instead of through
     * {@link #handleContainerItemAction} since it targets a real slot, not the held item.
     *
     * @param wholeStack drain every container in the slot, one at a time, instead of just the first.
     */
    private void emptySlotContainer(final EntityPlayerMP player, final Slot slot, final boolean wholeStack) {
        if (this.getPowerSource() == null || this.getCellInventory() == null) {
            return;
        }

        final ItemStack initial = slot.getStack();
        if (initial.isEmpty()) {
            return;
        }

        final int iterations = wholeStack ? initial.getCount() : 1;
        ItemStack resultTemplate = ItemStack.EMPTY;
        int processed = 0;

        for (int i = 0; i < iterations; i++) {
            final ContainerItemStrategy.Context ctx = ContainerItemStrategies.openContext(initial, null);
            if (ctx == null || !this.drainContainer(ctx, i > 0)) {
                break;
            }
            resultTemplate = ctx.getContainer();
            processed++;
        }

        this.settleStackResult(player, initial, resultTemplate, processed, slot::putStack);
    }

    /**
     * Applies the net effect of filling/emptying {@code processed} out of {@code original}'s units:
     * if every unit was processed, {@code setPrimary} gets the whole result stack, ready to be poured or
     * filled further right away; otherwise it gets whatever is left unprocessed, and the processed units
     * are merged into one stack and handed to the player's inventory - dropped at their feet as that one
     * stack if there is no room, rather than spilling out one at a time.
     */
    private void settleStackResult(final EntityPlayerMP player, final ItemStack original, final ItemStack resultTemplate,
            final int processed, final Consumer<ItemStack> setPrimary) {
        if (processed <= 0) {
            return;
        }

        final int remaining = original.getCount() - processed;
        final ItemStack resultStack = resultTemplate.copy();
        resultStack.setCount(processed);

        if (remaining <= 0) {
            setPrimary.accept(resultStack);
            return;
        }

        final ItemStack remainder = original.copy();
        remainder.setCount(remaining);
        setPrimary.accept(remainder);

        if (!player.inventory.addItemStackToInventory(resultStack)) {
            player.dropItem(resultStack, false);
        }
    }

    protected void updateHeld(final EntityPlayerMP p) {
        if (Platform.isServer()) {
            try {
                NetworkHandler.instance()
                        .sendTo(
                                new PacketInventoryAction(InventoryAction.UPDATE_HAND, 0, GenericStack.fromItemStack(p.inventory.getItemStack())),
                                p);
            } catch (final IOException e) {
                AELog.debug(e);
            }
        }
    }

    protected ItemStack transferStackToContainer(final ItemStack input) {
        return this.shiftStoreItem(input);
    }

    private ItemStack shiftStoreItem(final ItemStack input) {
        if (this.getPowerSource() == null || this.getCellInventory() == null) {
            return input;
        }

        final AEItemKey what = AEItemKey.of(input);
        if (what == null) {
            return input;
        }

        final long inserted = Platform.poweredInsert(this.getPowerSource(), this.getCellInventory(), what, input.getCount(), this.getActionSource());
        final long remaining = input.getCount() - inserted;

        if (remaining <= 0) {
            return ItemStack.EMPTY;
        }
        return what.toStack((int) remaining);
    }

    private void updateSlot(final Slot clickSlot) {
        if (this.syncHeld > 0) {
            this.syncWanted = true;
        } else {
            this.detectAndSendChanges();
        }
    }

    /**
     * Holds the syncs a move asks for until {@link #releaseSync()}: one move touches many slots, and every
     * sync diffs the whole screen, which on a wireless terminal means the whole network listing.
     */
    private void holdSync() {
        this.syncHeld++;
    }

    private void releaseSync() {
        if (--this.syncHeld == 0 && this.syncWanted) {
            this.syncWanted = false;
            this.detectAndSendChanges();
        }
    }

    private void sendCustomName() {
        if (!this.sentCustomName) {
            this.sentCustomName = true;
            if (Platform.isServer()) {
                ICustomNameObject name = null;

                if (this.part instanceof ICustomNameObject) {
                    name = (ICustomNameObject) this.part;
                }

                if (this.tileEntity instanceof ICustomNameObject) {
                    name = (ICustomNameObject) this.tileEntity;
                }

                if (this.obj instanceof ICustomNameObject) {
                    name = (ICustomNameObject) this.obj;
                }

                if (this instanceof ICustomNameObject) {
                    name = (ICustomNameObject) this;
                }

                if (name != null) {
                    if (name.hasCustomInventoryName()) {
                        this.setCustomName(name.getCustomInventoryName());
                    }

                    if (this.getCustomName() != null) {
                        try {
                            NetworkHandler.instance()
                                    .sendTo(new PacketValueConfig("CustomName", this.getCustomName()),
                                            (EntityPlayerMP) this.getInventoryPlayer().player);
                        } catch (final IOException e) {
                            AELog.debug(e);
                        }
                    }
                }
            }
        }
    }

    public void swapSlotContents(final int slotA, final int slotB) {
        if (!this.verifyHost()) {
            return;
        }

        final Slot a = this.getSlot(slotA);
        final Slot b = this.getSlot(slotB);

        // NPE protection...
        if (a == null || b == null) {
            return;
        }

        final ItemStack isA = a.getStack();
        final ItemStack isB = b.getStack();

        // something to do?
        if (isA.isEmpty() && isB.isEmpty()) {
            return;
        }

        // can take?

        if (!isA.isEmpty() && !a.canTakeStack(this.getInventoryPlayer().player)) {
            return;
        }

        if (!isB.isEmpty() && !b.canTakeStack(this.getInventoryPlayer().player)) {
            return;
        }

        // swap valid?

        if (!isB.isEmpty() && !a.isItemValid(isB)) {
            return;
        }

        if (!isA.isEmpty() && !b.isItemValid(isA)) {
            return;
        }

        ItemStack testA = isB.isEmpty() ? ItemStack.EMPTY : isB.copy();
        ItemStack testB = isA.isEmpty() ? ItemStack.EMPTY : isA.copy();

        // Only one of these applies: the remainder the first leaves goes back where it came from and needs
        // no ceiling. getItemStackLimit, not getSlotStackLimit - a hotbar slot takes exactly one bucket.
        boolean split = false;

        if (!testA.isEmpty() && testA.getCount() > a.getItemStackLimit(testA)) {
            if (!testB.isEmpty()) {
                return;
            }

            final int totalA = testA.getCount();
            testA.setCount(a.getItemStackLimit(testA));
            testB = testA.copy();

            testB.setCount(totalA - testA.getCount());
            split = true;
        }

        if (!split && !testB.isEmpty() && testB.getCount() > b.getItemStackLimit(testB)) {
            if (!testA.isEmpty()) {
                return;
            }

            final int totalB = testB.getCount();
            testB.setCount(b.getItemStackLimit(testB));
            testA = testB.copy();

            testA.setCount(totalB - testA.getCount());
        }

        a.putStack(testA);
        b.putStack(testB);
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType clickTypeIn, @NotNull EntityPlayer player) {
        if (clickTypeIn == ClickType.SWAP && this.locked.contains(dragType)) {
            return ItemStack.EMPTY;
        }
        if (!this.verifyHost()) {
            return ItemStack.EMPTY;
        }
        if (slotId >= 0) {
            final var slot = this.getSlot(slotId);
            if (slot instanceof SlotDisabled) {
                return ItemStack.EMPTY;
            }

            if (slot instanceof AppEngSlot appEngSlot && clickTypeIn == ClickType.PICKUP) {
                var slotStack = slot.getStack();
                var draggedStack = this.invPlayer.getItemStack();

                // The default vanilla behavior assumes that slots can't hold more items than the default stack size.
                // Thus, it's possible to underflow the vanilla code when clicking non-empty slots with an item stack.
                if (!draggedStack.isEmpty()) {
                    if (appEngSlot.isItemValid(draggedStack)) {
                        if (slotStack.getItem() == draggedStack.getItem() && slotStack.getMetadata() == draggedStack.getMetadata() && ItemStack.areItemStackTagsEqual(slotStack, draggedStack)) {
                            // Slot size or stack size, whichever is smaller.
                            var maxSize = Math.min(appEngSlot.getSlotStackLimit(), draggedStack.getMaxStackSize());

                            // The maximum number of items that can be inserted into the slot, non-negative.
                            var maxInsertable = Math.min(draggedStack.getCount(),
                                    Math.max(0, maxSize - appEngSlot.getStack().getCount()));

                            if (maxInsertable != 0) {
                                var toInsert = Math.min(maxInsertable, dragType == 0 ? maxInsertable : 1);

                                // Grown on a copy: a slot may hand out a fresh stack every time (an
                                // interface's storage row does), and growing that one changed nothing.
                                final ItemStack merged = slotStack.copy();
                                merged.grow(toInsert);
                                draggedStack.shrink(toInsert);

                                slot.putStack(merged);
                                return ItemStack.EMPTY;
                            }

                            // The slot holds as much as a click may add, or more (an interface's storage
                            // row holds up to 512). Vanilla would work out a negative amount to move and
                            // pull the difference onto the cursor.
                            return ItemStack.EMPTY;
                        }
                    }
                }
                // Fixes taking and halving issues from oversized slots.
                else if (dragType == 0 || dragType == 1) {
                    if (slot.canTakeStack(player) && !slotStack.isEmpty()) {
                        var result = slotStack.copy();
                        var toTake = Math.min(slotStack.getCount(), slotStack.getMaxStackSize());
                        this.invPlayer.setItemStack(slot.decrStackSize(dragType == 0 ? toTake : (toTake + 1) / 2));

                        slot.putStack(slot.getStack());
                        return result;
                    }
                }

            }
        }
        return super.slotClick(slotId, dragType, clickTypeIn, player);
    }

    public void onUpdate(final String field, final Object oldValue, final Object newValue) {

    }

    public void onSlotChange(final Slot s) {

    }

    public boolean isValidForSlot(final Slot s, final ItemStack i) {
        return true;
    }

    public MEStorage getCellInventory() {
        return this.cellInv;
    }

    public void setCellInventory(final MEStorage cellInv) {
        this.cellInv = cellInv;
    }

    public String getCustomName() {
        return this.customName;
    }

    public void setCustomName(final String customName) {
        this.customName = customName;
    }

    public InventoryPlayer getInventoryPlayer() {
        return this.invPlayer;
    }

    public boolean isValidContainer() {
        return this.isContainerValid;
    }

    public void setValidContainer(final boolean isContainerValid) {
        this.isContainerValid = isContainerValid;
    }

    public ContainerOpenContext getOpenContext() {
        return this.openContext;
    }

    public void setOpenContext(final ContainerOpenContext openContext) {
        this.openContext = openContext;
    }

    public IEnergySource getPowerSource() {
        return this.powerSrc;
    }

    public void setPowerSource(final IEnergySource powerSrc) {
        this.powerSrc = powerSrc;
    }
}
