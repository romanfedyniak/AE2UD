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

package appeng.helpers;

import appeng.api.upgrades.CardTrait;
import appeng.api.upgrades.CardTraits;


import appeng.api.config.*;
import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.implementations.IUpgradeableHost;
import appeng.api.implementations.tiles.ICraftingMachine;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingProviderHelper;
import appeng.api.networking.crafting.MachineIdentity;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.events.MENetworkCraftingPatternChange;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.behaviors.ExternalStorageStrategy;
import appeng.api.behaviors.GenericSlotCapacities;
import appeng.api.behaviors.StackExportStrategy;
import appeng.api.behaviors.GenericInventoryAdapters;
import appeng.api.behaviors.StackWorldBehaviors;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageMonitorableAccessor;
import appeng.api.storage.MEStorage;
import appeng.api.util.AECableType;
import appeng.api.util.AEPartLocation;
import appeng.api.util.DimensionalCoord;
import appeng.api.util.IConfigManager;
import appeng.capabilities.Capabilities;
import appeng.core.AELog;
import appeng.core.settings.TickRates;
import appeng.hooks.TickHandler;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import appeng.me.helpers.MachineSource;

import appeng.me.storage.GenericStackInvStorage;
import appeng.me.storage.NullInventory;
import appeng.me.storage.ReportingStorageView;
import appeng.parts.automation.StackUpgradeInventory;
import appeng.parts.automation.UpgradeInventory;
import appeng.parts.misc.PartInterface;
import appeng.parts.p2p.PartP2PInterface;
import appeng.tile.inventory.AppEngInternalAEInventory;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.tile.networking.TileCableBus;
import appeng.util.ConfigManager;
import appeng.util.IConfigManagerHost;
import appeng.util.InventoryAdaptor;
import appeng.util.Platform;
import appeng.util.inv.*;
import com.google.common.collect.ImmutableSet;
import com.google.common.primitives.Ints;
import de.ellpeck.actuallyadditions.api.tile.IPhantomTile;
import gregtech.api.block.machines.BlockMachine;
import gregtech.api.metatileentity.MetaTileEntity;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.wrapper.SidedInvWrapper;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static appeng.api.config.LockCraftingMode.LOCK_UNTIL_PULSE;
import static appeng.api.config.LockCraftingMode.LOCK_UNTIL_RESULT;
import static appeng.helpers.ItemStackHelper.stackFromNBT;
import static appeng.helpers.ItemStackHelper.stackToNBT;


public class DualityInterface implements IGridTickable, MEStorage, IInventoryDestination, IAEAppEngInventory, IConfigManagerHost, ICraftingProvider, IUpgradeableHost, ICraftPriorityTarget {
    private static final GenericStack[] EMPTY_EXTRAS = new GenericStack[0];
    public static final int NUMBER_OF_STORAGE_SLOTS = 9;
    /**
     * An interface slot holds eight standard slots' worth, not one. That is where the fork's 512 items per
     * slot came from - the deleted {@code AppEngInternalOversizedInventory} was constructed with
     * {@code maxStack = 512}, eight times a stack - and applying the same multiple to every key type gives
     * 32 buckets of fluid rather than the four a standard slot holds.
     */
    private static final long SLOT_CAPACITY_MULTIPLE = 8;
    public static final int NUMBER_OF_CONFIG_SLOTS = 9;
    public static final int NUMBER_OF_PATTERN_SLOTS = 36;

    private static final Collection<Block> BAD_BLOCKS = ConcurrentHashMap.newKeySet();
    private final GenericStack[] requireWork = {null, null, null, null, null, null, null, null, null};
    private final MultiCraftingTracker craftingTracker;
    private final AENetworkProxy gridProxy;
    private final IInterfaceHost iHost;
    private final IActionSource mySource;
    private final IActionSource interfaceRequestSource;
    private final ConfigManager cm = new ConfigManager(this);
    private final AppEngInternalAEInventory config = new AppEngInternalAEInventory(this, NUMBER_OF_CONFIG_SLOTS, 512);
    private final GenericStackInv storage;
    /** The item face of {@link #storage}, for the neighbours and GUIs that speak {@code IItemHandler}. */
    private final IItemHandlerModifiable storageItems;
    private final GenericInventoryAdapters.Cache adapters;
    /** The item and fluid handlers machines push into, built on first use; see {@link ReturnedItems}. */
    private IItemHandlerModifiable returnedItems;
    private IFluidHandler returnedFluids;
    private final AppEngInternalInventory patterns = new AppEngInternalInventory(this, NUMBER_OF_PATTERN_SLOTS, 1);
    /** The network's storage, covering every registered key type. Swapped out as the grid connects/disconnects. */
    private MEStorage networkStorage = NullInventory.of();
    private final UpgradeInventory upgrades;
    private final Accessor accessor = new Accessor();
    private boolean hasConfig = false;
    private int priority;
    /** What a craft this interface orders is worth against the other running jobs. */
    private int craftPriority;
    private Set<ICraftingPatternDetails> craftingList = null;
    private List<ItemStack> waitingToSend = null;
    private MEStorage destination;
    private int isWorking = -1;
    private EnumSet<EnumFacing> visitedFaces = EnumSet.noneOf(EnumFacing.class);
    private EnumMap<EnumFacing, List<ItemStack>> waitingToSendFacing = new EnumMap<>(EnumFacing.class);
    /** The non-item ingredients each face did not take in full, waiting to go in. */
    private final EnumMap<EnumFacing, PendingExtras> pendingExtras = new EnumMap<>(EnumFacing.class);
    /** The last pattern each face was handed, which is what smart blocking lets through a second time. */
    private final EnumMap<EnumFacing, ICraftingPatternDetails> lastRan = new EnumMap<>(EnumFacing.class);
    /** Set when the last refused push met only a busy machine that makes the pattern. */
    private boolean refusedAsBusy;

    /**
     * Every key type other than items that some pattern here pushes. What blocking has to look for in a
     * neighbour beside its item slots, when there is no pattern in hand to ask - which is {@link #isBusy()}.
     */
    private Set<AEKeyType> pushedTypes = Collections.emptySet();
    private boolean resetConfigCache = true;
    private MEStorage configCachedHandler;
    /** What a neighbour without access is shown: the interface's own slots. */
    private MEStorage restrictedView;

    /** What the comparators around were told last; -1 before the first time. */
    private int comparatorLevel = -1;
    private boolean comparatorQueued;

    private YesNo redstoneState = YesNo.UNDECIDED;

    @Nullable
    private UnlockCraftingEvent unlockEvent;
    @Nullable
    private GenericStack unlockStack;

    public DualityInterface(final AENetworkProxy networkProxy, final IInterfaceHost ih) {
        this.gridProxy = networkProxy;
        this.gridProxy.setFlags(GridFlags.REQUIRE_CHANNEL);

        this.upgrades = new StackUpgradeInventory(this.gridProxy.getMachineRepresentation(), this, 4);
        this.cm.registerSetting(Settings.BLOCK, BlockingMode.NO);
        this.cm.registerSetting(Settings.PATTERN_ACCESS_TERMINAL, YesNo.YES);
        this.cm.registerSetting(Settings.UNLOCK, LockCraftingMode.NONE);

        this.iHost = ih;
        this.craftingTracker = new MultiCraftingTracker(this.iHost, 9, this);

        final MachineSource actionSource = new MachineSource(this.iHost);
        this.mySource = actionSource;
        this.storage = new GenericStackInv(this::onStorageChanged, NUMBER_OF_STORAGE_SLOTS,
                what -> SLOT_CAPACITY_MULTIPLE * GenericSlotCapacities.get(what));
        this.storageItems = new GenericStackItemHandler(this.storage);
        this.adapters = new GenericInventoryAdapters.Cache(this.storage, this::getStorageGrid, this.mySource);

        this.interfaceRequestSource = new InterfaceRequestSource(this.iHost);
    }

    /** The network for what machines push into the interface, or null while the interface is off (no channel). */
    @Nullable
    private IStorageService getStorageGrid() {
        if (!this.gridProxy.isActive()) {
            return null;
        }
        try {
            return this.gridProxy.getStorage();
        } catch (GridAccessException e) {
            return null;
        }
    }

    /** No item inventory on that side (a pipe or a cable of the mod), or no tile at all: nothing in it blocks. */
    private static boolean invIsCustomBlocking(@Nullable BlockingInventoryAdaptor inv) {
        return inv != null && inv.containsBlockingItems();
    }

    @Override
    public void saveChanges() {
        this.iHost.saveChanges();
    }

    @Override
    public void onChangeInventory(final IItemHandler inv, final int slot, final InvOperation mc, final ItemStack removed, final ItemStack added) {
        if (this.isWorking == slot) {
            return;
        }

        // Deliberately not gated on "something was actually added or removed": for a wrapped key both are
        // one placeholder item, so a changed *amount* looks like no change at all from here.
        if (inv == this.config) {
            boolean cfg = hasConfig();
            this.readConfig();
            if (cfg != hasConfig) {
                resetConfigCache = true;
                this.notifyNeighbors();
            }
        } else if (inv == this.patterns && (!removed.isEmpty() || !added.isEmpty())) {
            this.updateCraftingList();
        }
    }

    /**
     * A slot of {@link #storage} changed. Re-plans that slot and wakes or sleeps the machine accordingly.
     * <p>
     * {@code slot < 0} means "the whole inventory was replaced", which is what a world load looks like.
     */
    private void onStorageChanged(final GenericStackInv inv, final int slot) {
        final boolean had = this.hasWorkToDo();

        if (slot < 0) {
            for (int x = 0; x < NUMBER_OF_STORAGE_SLOTS; x++) {
                this.updatePlan(x);
            }
        } else {
            this.updatePlan(slot);
            this.markForSaving();
            this.queueComparatorUpdate();
        }

        final boolean now = this.hasWorkToDo();

        if (had != now) {
            try {
                if (now) {
                    this.gridProxy.getTick().alertDevice(this.gridProxy.getNode());
                } else {
                    this.gridProxy.getTick().sleepDevice(this.gridProxy.getNode());
                }
            } catch (final GridAccessException e) {
                // :P
            }
        }
    }

    /**
     * Has the chunk saved, and nothing else: the stock and the send queues change many times a tick, while
     * {@link #saveChanges()} also has every block around look at this one again.
     */
    private void markForSaving() {
        final TileEntity te = this.iHost.getTileEntity();
        if (te != null && te.getWorld() != null && !te.getWorld().isRemote) {
            te.getWorld().markChunkDirty(te.getPos(), te);
        }
    }

    /** Only the block has a comparator output. It is read once at the end of the tick, however often the stock changed. */
    private void queueComparatorUpdate() {
        if (this.comparatorQueued || !(this.iHost instanceof TileEntity te) || te.getWorld() == null || te.getWorld().isRemote) {
            return;
        }
        this.comparatorQueued = true;
        TickHandler.INSTANCE.addCallable(null, world -> {
            this.comparatorQueued = false;
            final int level = this.getComparatorLevel();
            if (level != this.comparatorLevel && !te.isInvalid()) {
                this.comparatorLevel = level;
                te.getWorld().updateComparatorOutputLevel(te.getPos(), te.getBlockType());
            }
            return null;
        });
    }

    public void writeToNBT(final NBTTagCompound data) {
        this.config.writeToNBT(data, "config");
        this.patterns.writeToNBT(data, "patterns");
        this.storage.writeToNBT(data, "storage");
        this.upgrades.writeToNBT(data, "upgrades");
        this.cm.writeToNBT(data);
        this.craftingTracker.writeToNBT(data);
        data.setInteger("priority", this.priority);
        data.setInteger("craftPriority", this.craftPriority);

        if (unlockEvent == UnlockCraftingEvent.PULSE) {
            data.setByte("unlockEvent", (byte) 1);
        } else if (unlockEvent == UnlockCraftingEvent.RESULT) {
            if (unlockStack != null) {
                data.setByte("unlockEvent", (byte) 2);
                NBTTagCompound unlockStackTag = new NBTTagCompound();
                GenericStack.writeTag(unlockStackTag, unlockStack);
                data.setTag("unlockStack", unlockStackTag);
            } else {
                AELog.error("Saving MEInterface {}, locked waiting for stack, but stack is null!", iHost);
            }
        }
        final NBTTagList waitingToSend = new NBTTagList();
        if (this.waitingToSend != null) {
            for (final ItemStack is : this.waitingToSend) {
                final NBTTagCompound itemNBT = stackToNBT(is);
                waitingToSend.appendTag(itemNBT);
            }
        }
        data.setTag("waitingToSend", waitingToSend);

        NBTTagCompound sidedWaitList = new NBTTagCompound();

        // Every face that has something waiting, not only the ones the interface works on now: a wrench may have
        // turned it since, and the tick still delivers to every face in the list.
        if (this.waitingToSendFacing != null) {
            for (final Map.Entry<EnumFacing, List<ItemStack>> waiting : this.waitingToSendFacing.entrySet()) {
                NBTTagList waitingListSided = new NBTTagList();
                for (final ItemStack is : waiting.getValue()) {
                    final NBTTagCompound itemNBT = stackToNBT(is);
                    waitingListSided.appendTag(itemNBT);
                }
                sidedWaitList.setTag(waiting.getKey().name(), waitingListSided);
            }
        }
        data.setTag("sidedWaitList", sidedWaitList);

        final NBTTagCompound sidedExtras = new NBTTagCompound();
        this.pendingExtras.forEach((side, extras) -> extras.writeToNBT(sidedExtras, side.name()));
        data.setTag("sidedWaitExtras", sidedExtras);
    }

    public void readFromNBT(final NBTTagCompound data) {
        this.waitingToSend = null;
        final NBTTagList waitingList = data.getTagList("waitingToSend", 10);
        if (waitingList != null) {
            for (int x = 0; x < waitingList.tagCount(); x++) {
                final NBTTagCompound c = waitingList.getCompoundTagAt(x);
                if (c != null) {
                    final ItemStack is = stackFromNBT(c);
                    this.addToSendList(is);
                }
            }
        }

        this.waitingToSendFacing = null;
        final NBTTagCompound waitingListSided = data.getCompoundTag("sidedWaitList");

        for (EnumFacing s : EnumFacing.values()) {
            if (waitingListSided.hasKey(s.name())) {
                NBTTagList w = waitingListSided.getTagList(s.name(), 10);
                for (int x = 0; x < w.tagCount(); x++) {
                    final NBTTagCompound c = w.getCompoundTagAt(x);
                    if (c != null) {
                        final ItemStack is = stackFromNBT(c);
                        this.addToSendListFacing(is, EnumFacing.byIndex(s.getIndex()));
                    }
                }
            }
        }

        this.pendingExtras.clear();
        final NBTTagCompound sidedExtras = data.getCompoundTag("sidedWaitExtras");
        for (final EnumFacing s : EnumFacing.values()) {
            if (sidedExtras.hasKey(s.name())) {
                final PendingExtras extras = new PendingExtras();
                extras.readFromNBT(sidedExtras, s.name());
                if (!extras.isEmpty()) {
                    this.pendingExtras.put(s, extras);
                }
            }
        }

        this.craftingTracker.readFromNBT(data);
        this.craftPriority = data.getInteger("craftPriority");

        // fix upgrade slot size mismatch
        NBTTagCompound up = data.getCompoundTag("upgrades");
        if (up.hasKey("Size") && up.getInteger("Size") != this.upgrades.getSlots()) {
            up.setInteger("Size", this.upgrades.getSlots());
            this.upgrades.writeToNBT(up, "upgrades");
        }

        this.upgrades.readFromNBT(data, "upgrades");
        this.config.readFromNBT(data, "config");

        NBTTagCompound pa = data.getCompoundTag("patterns");
        if (pa.hasKey("Size") && pa.getInteger("Size") != this.patterns.getSlots()) {
            pa.setInteger("Size", this.patterns.getSlots());
            this.upgrades.writeToNBT(pa, "patterns");
        }

        this.patterns.readFromNBT(data, "patterns");
        this.storage.readFromNBT(data, "storage");
        this.priority = data.getInteger("priority");
        this.cm.readFromNBT(data);
        this.readConfig();
        this.updateCraftingList();

        var unlockEventType = data.getByte("unlockEvent");

        this.unlockEvent = switch (unlockEventType) {
            case 0 -> null;
            case 1 -> UnlockCraftingEvent.PULSE;
            case 2 -> UnlockCraftingEvent.RESULT;
            default -> {
                AELog.error("Unknown unlock event type {} in NBT for MEInterface: {}", unlockEventType, data);
                yield null;
            }
        };

        if (this.unlockEvent == UnlockCraftingEvent.RESULT) {
            this.unlockStack = GenericStack.readTag(data.getCompoundTag("unlockStack"));
            if (this.unlockStack == null) {
                AELog.error("Could not load unlock stack for MEInterface from NBT: {}", data);
            }
        } else {
            this.unlockStack = null;
        }
    }

    private void addToSendList(final ItemStack is) {
        if (is.isEmpty()) {
            return;
        }

        if (this.waitingToSend == null) {
            this.waitingToSend = new ArrayList<>();
        }

        this.waitingToSend.add(is);

        try {
            this.gridProxy.getTick().wakeDevice(this.gridProxy.getNode());
        } catch (final GridAccessException e) {
            // :P
        }
    }

    private void addToSendListFacing(final ItemStack is, EnumFacing f) {
        if (is.isEmpty()) {
            return;
        }
        if (this.waitingToSendFacing == null) {
            this.waitingToSendFacing = new EnumMap<>(EnumFacing.class);
        }

        this.waitingToSendFacing.computeIfAbsent(f, k -> new ArrayList<>());

        this.waitingToSendFacing.get(f).add(is);

        try {
            this.gridProxy.getTick().wakeDevice(this.gridProxy.getNode());
        } catch (final GridAccessException e) {
            // :P
        }
    }

    private void readConfig() {
        this.hasConfig = false;

        for (final ItemStack p : this.config) {
            if (!p.isEmpty()) {
                this.hasConfig = true;
                break;
            }
        }

        final boolean had = this.hasWorkToDo();

        for (int x = 0; x < NUMBER_OF_CONFIG_SLOTS; x++) {
            this.updatePlan(x);
        }

        final boolean has = this.hasWorkToDo();

        if (had != has) {
            try {
                if (has) {
                    this.gridProxy.getTick().alertDevice(this.gridProxy.getNode());
                } else {
                    this.gridProxy.getTick().sleepDevice(this.gridProxy.getNode());
                }
            } catch (final GridAccessException e) {
                // :P
            }
        }
        this.notifyNeighbors();
    }

    /**
     * Decodes every pattern again, since the recipes behind them may have changed: what one makes, or whether
     * it still makes anything at all.
     */
    public void rereadPatterns() {
        this.updateCraftingList(true);
    }

    private void updateCraftingList() {
        this.updateCraftingList(false);
    }

    private void updateCraftingList(final boolean reread) {
        final Boolean[] accountedFor = new Boolean[this.patterns.getSlots()];
        Arrays.fill(accountedFor, false);

        if (!this.gridProxy.isReady()) {
            return;
        }

        boolean removed = false;

        if (reread && this.craftingList != null && !this.craftingList.isEmpty()) {
            this.craftingList.clear();
            removed = true;
        }

        if (this.craftingList != null) {
            final Iterator<ICraftingPatternDetails> i = this.craftingList.iterator();
            while (i.hasNext()) {
                final ICraftingPatternDetails details = i.next();
                boolean found = false;

                for (int x = 0; x < accountedFor.length; x++) {
                    final ItemStack is = this.patterns.getStackInSlot(x);
                    if (details.getPattern() == is) {
                        accountedFor[x] = found = true;
                    }
                }

                if (!found) {
                    removed = true;
                    i.remove();
                }
            }
        }

        boolean newPattern = false;

        for (int x = 0; x < accountedFor.length; x++) {
            if (!accountedFor[x]) {
                newPattern = true;
                this.addToCraftingList(this.patterns.getStackInSlot(x));
            }
        }

        if (removed) {
            // A face remembering a pattern this interface no longer carries would hold the exception open
            // for a recipe it cannot run.
            this.lastRan.values().removeIf(pattern -> !this.craftingList.contains(pattern));
        }

        if (newPattern || removed) {
            this.pushedTypes = this.craftingList == null ? Collections.emptySet() : typesOf(this.craftingList);

            try {
                this.gridProxy.getGrid().postEvent(new MENetworkCraftingPatternChange(this, this.gridProxy.getNode()));
            } catch (GridAccessException e) {
                e.printStackTrace();
            }
        }
    }

    private boolean hasWorkToDo() {

        if (hasItemsToSend()) {
            return true;
        }

        if (hasItemsToSendFacing() || !this.pendingExtras.isEmpty()) {
            return true;
        }

        for (final GenericStack requiredWork : this.requireWork) {
            if (requiredWork != null) {
                return true;
            }
        }
        return false;
    }

    private void updatePlan(final int slot) {
        GenericStack req = this.config.getAEStackInSlot(slot);
        if (req != null && req.amount() <= 0) {
            this.config.setStackInSlot(slot, ItemStack.EMPTY);
            req = null;
        }

        // Both sides are keys now, so this no longer has to ask what type anything is. The guard that used
        // to sit here - "a non-item request counts as an empty slot" - was a stopgap for a storage that
        // could only hold ItemStacks; usePlan is what still decides whether the work can actually be done.
        // A slot cannot hold more than its capacity, so asking for more is asking for a plan that can never
        // complete: usePlan checks the whole amount fits before moving anything, so an over-large request
        // used to fail on every tick and the slot stayed at whatever had been stocked before it was raised.
        // Clamping means the interface stocks as much as it can hold and then rests.
        if (req != null) {
            final long capacity = this.storage.getCapacity(req.what());
            if (req.amount() > capacity) {
                req = new GenericStack(req.what(), capacity);
            }
        }

        final GenericStack stored = this.storage.getStack(slot);

        if (req == null && stored != null) {
            this.requireWork[slot] = new GenericStack(stored.what(), -stored.amount());
        } else if (req != null) {
            if (stored == null) {
                // Nothing stored: fetch the lot.
                this.requireWork[slot] = req;
            } else if (req.what().equals(stored.what())) {
                // Right key, so only the amount can be wrong.
                this.requireWork[slot] = req.amount() == stored.amount()
                        ? null
                        : new GenericStack(req.what(), req.amount() - stored.amount());
            } else {
                // Wrong key: put it back before fetching what was asked for.
                this.requireWork[slot] = new GenericStack(stored.what(), -stored.amount());
            }
        } else {
            this.requireWork[slot] = null;
        }

        if (this.requireWork[slot] == null || this.requireWork[slot].amount() < 0) {
            this.craftingTracker.dropWaitingPlan(slot);
        }
    }

    public void notifyNeighbors() {
        if (this.gridProxy.isActive()) {
            try {
                this.gridProxy.getGrid().postEvent(new MENetworkCraftingPatternChange(this, this.gridProxy.getNode()));
                this.gridProxy.getTick().wakeDevice(this.gridProxy.getNode());
            } catch (final GridAccessException e) {
                // :P
            }
        }

        final TileEntity te = this.iHost.getTileEntity();
        if (te != null && te.getWorld() != null) {
            Platform.notifyBlocksOfNeighbors(te.getWorld(), te.getPos());
        }
    }

    private void addToCraftingList(final ItemStack is) {
        if (is.isEmpty()) {
            return;
        }

        if (is.getItem() instanceof ICraftingPatternItem cpi) {
            final ICraftingPatternDetails details = cpi.getPatternForItem(is, this.iHost.getTileEntity().getWorld());

            if (details != null) {
                if (this.craftingList == null) {
                    this.craftingList = new ObjectOpenHashSet<>();
                }

                this.craftingList.add(details);
            }
        }
    }

    private boolean hasItemsToSend() {
        return this.waitingToSend != null && !this.waitingToSend.isEmpty();
    }

    private boolean hasItemsToSendFacing() {
        if (waitingToSendFacing != null) {
            for (EnumFacing enumFacing : waitingToSendFacing.keySet()) {
                if (!waitingToSendFacing.get(enumFacing).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Nine to a row: the row the interface is born with, plus one for every expansion card. */
    public int getUsablePatternSlots() {
        return 9 * (1 + this.getInstalledPoints(CardTraits.PATTERN_EXPANSION));
    }

    /** How many pattern slots would be left if the card in that upgrade slot were taken out. */
    public int getUsablePatternSlotsWithout(final int upgradeSlot) {
        return 9 * (1 + this.upgrades.getInstalledPointsWithout(CardTraits.PATTERN_EXPANSION, upgradeSlot));
    }

    /**
     * Only when nothing stands in the rows that card pays for. This used to hand the card over and spill
     * those patterns on the floor.
     */
    public boolean canRemoveUpgrade(final int upgradeSlot) {
        return this.firstStrandedPattern(upgradeSlot) < 0;
    }

    /** @return the first pattern taking that card would strand, or -1. */
    public int firstStrandedPattern(final int upgradeSlot) {
        final int remaining = this.getUsablePatternSlotsWithout(upgradeSlot);

        for (int slot = remaining; slot < this.patterns.getSlots(); slot++) {
            if (!this.patterns.getStackInSlot(slot).isEmpty()) {
                return slot;
            }
        }

        return -1;
    }

    public void dropExcessPatterns() {
        IItemHandler patterns = getPatterns();

        List<ItemStack> dropList = new ArrayList<>();
        for (int invSlot = 0; invSlot < patterns.getSlots(); invSlot++) {
            if (invSlot >= this.getUsablePatternSlots()) {
                ItemStack is = patterns.getStackInSlot(invSlot);
                if (is.isEmpty()) {
                    continue;
                }
                dropList.add(patterns.extractItem(invSlot, Integer.MAX_VALUE, false));
            }
        }
        if (dropList.size() > 0) {
            World world = this.getLocation().getWorld();
            BlockPos blockPos = this.getLocation().getPos();
            Platform.spawnDrops(world, blockPos, dropList);
        }

        this.gridProxy.setIdlePowerUsage(Math.pow(4, (this.getInstalledPoints(CardTraits.PATTERN_EXPANSION))));
    }

    @Override
    public boolean canInsert(final ItemStack stack) {
        final AEItemKey what = AEItemKey.of(stack);
        final long inserted = this.destination.insert(what, stack.getCount(), Actionable.SIMULATE, null);
        return inserted != 0;
    }

    public IItemHandler getConfig() {
        return this.config;
    }

    /**
     * What a comparator reads: how full the nine slots are, each against its own capacity. Read through the item
     * view this was a slot of 64, while a slot holds eight stacks.
     */
    public int getComparatorLevel() {
        float fill = 0;
        boolean any = false;
        for (int slot = 0; slot < NUMBER_OF_STORAGE_SLOTS; slot++) {
            final GenericStack stack = this.storage.getStack(slot);
            if (stack != null) {
                any = true;
                fill += (float) stack.amount() / this.storage.getCapacity(stack.what());
            }
        }
        return any ? MathHelper.floor(fill / NUMBER_OF_STORAGE_SLOTS * 14.0F) + 1 : 0;
    }

    public IItemHandler getPatterns() {
        return this.patterns;
    }

    public void gridChanged() {
        try {
            this.networkStorage = this.gridProxy.getStorage().getInventory();
        } catch (final GridAccessException gae) {
            this.networkStorage = NullInventory.of();
        }

        this.notifyNeighbors();
    }

    public AECableType getCableConnectionType(final AEPartLocation dir) {
        return AECableType.SMART;
    }

    public DimensionalCoord getLocation() {
        return new DimensionalCoord(this.iHost.getTileEntity());
    }

    public IItemHandler getInternalInventory() {
        // Network-first, exactly as the old AppEngNetworkInventory was: something pushed into an interface
        // belongs in the network, not in the interface's nine slots.
        return this.returnedItems();
    }

    private IItemHandlerModifiable returnedItems() {
        if (this.returnedItems == null) {
            this.returnedItems = new ReturnedItems(this.adapters.get(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY));
        }
        return this.returnedItems;
    }

    private IFluidHandler returnedFluids() {
        if (this.returnedFluids == null) {
            this.returnedFluids = new ReturnedFluids(this.adapters.get(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY));
        }
        return this.returnedFluids;
    }

    @Override
    public TickingRequest getTickingRequest(final IGridNode node) {
        return new TickingRequest(TickRates.Interface.getMin(), TickRates.Interface.getMax(), !this.hasWorkToDo(), true);
    }

    @Override
    public TickRateModulation tickingRequest(final IGridNode node, final int ticksSinceLastCall) {
        if (!this.gridProxy.isActive()) {
            return TickRateModulation.SLEEP;
        }

        //Previous version might have items saved in this list
        //recover them
        boolean delivered = false;
        if (this.hasItemsToSend()) {
            delivered = this.pushItemsOut(this.iHost.getTargets());
        }

        if (hasItemsToSendFacing()) {
            for (EnumFacing enumFacing : waitingToSendFacing.keySet()) {
                delivered |= this.pushItemsOut(enumFacing);
            }
        }

        if (!this.pendingExtras.isEmpty()) {
            for (final EnumFacing side : EnumSet.copyOf(this.pendingExtras.keySet())) {
                delivered |= this.pushExtrasOut(side);
            }
        }

        if (delivered) {
            this.markForSaving();
        }

        final boolean couldDoWork = this.updateStorage();
        return this.hasWorkToDo() ? (couldDoWork ? TickRateModulation.URGENT : TickRateModulation.SLOWER) : TickRateModulation.SLEEP;
    }

    /** @return whether anything left the queue; the same for the other methods that empty one */
    private boolean pushItemsOut(final EnumSet<EnumFacing> possibleDirections) {
        if (!this.hasItemsToSend()) {
            return false;
        }

        boolean moved = false;

        final TileEntity tile = this.iHost.getTileEntity();
        final World w = tile.getWorld();

        final Iterator<ItemStack> i = this.waitingToSend.iterator();
        while (i.hasNext()) {
            ItemStack whatToSend = i.next();

            for (final EnumFacing s : possibleDirections) {
                final TileEntity te = loadedNeighbour(w, tile.getPos().offset(s));
                if (te == null) {
                    continue;
                }

                final InventoryAdaptor ad = InventoryAdaptor.getAdaptor(te, s.getOpposite());
                if (ad != null) {
                    final int waiting = whatToSend.getCount();
                    final ItemStack result = ad.addItems(whatToSend);
                    moved |= result.getCount() != waiting;

                    if (result.isEmpty()) {
                        whatToSend = ItemStack.EMPTY;
                    } else {
                        whatToSend.setCount(result.getCount());
                        whatToSend.setTagCompound(result.getTagCompound());
                    }

                    if (whatToSend.isEmpty()) {
                        break;
                    }
                }
            }

            if (whatToSend.isEmpty()) {
                i.remove();
            }
        }

        if (this.waitingToSend.isEmpty()) {
            this.waitingToSend = null;
        }
        return moved;
    }

    private boolean pushItemsOut(final EnumFacing s) {
        // The queue is null until something is actually queued, and is set back to null when it drains
        // (readFromNBT does the same). Every caller used to be one that had just queued something, so the
        // field could not be null here; a pattern whose ingredients are *all* non-items queues nothing and
        // still reaches this, because the fluids went straight out through the export strategy.
        if (this.waitingToSendFacing == null) {
            return false;
        }

        if (!this.waitingToSendFacing.containsKey(s) || (this.waitingToSendFacing.containsKey(s) && this.waitingToSendFacing.get(s).isEmpty())) {
            return false;
        }

        final TileEntity tile = this.iHost.getTileEntity();
        final World w = tile.getWorld();

        final TileEntity te = loadedNeighbour(w, tile.getPos().offset(s));
        if (te == null) {
            return false;
        }

        boolean moved = false;
        if (te instanceof IInterfaceHost || (te instanceof TileCableBus && ((TileCableBus) te).getPart(s.getOpposite()) instanceof PartInterface)) {
            try {
                IInterfaceHost targetTE;
                if (te instanceof IInterfaceHost) {
                    targetTE = (IInterfaceHost) te;
                } else {
                    targetTE = (IInterfaceHost) ((TileCableBus) te).getPart(s.getOpposite());
                }

                if (!targetTE.getInterfaceDuality().sameGrid(this.gridProxy.getGrid())) {
                    IStorageMonitorableAccessor mon = te.getCapability(Capabilities.STORAGE_MONITORABLE_ACCESSOR, s.getOpposite());
                    if (mon != null && Platform.canAccess(targetTE.getInterfaceDuality().gridProxy, this.mySource)) {
                        MEStorage inv = mon.getInventory(this.mySource);
                        if (inv != null) {
                            moved = this.insertWaiting(s, inv);
                        }
                    }
                } else {
                    // The two networks were joined since: what waited for the other one is this network's own now,
                    // and while it waits no pattern is pushed.
                    moved = this.insertWaiting(s, this.networkStorage);
                }
            } catch (GridAccessException e) {
                // A target whose node is not ready yet (its chunk just loaded) takes the items on a later tick.
                return false;
            }
            return moved;
        }

        final InventoryAdaptor ad = InventoryAdaptor.getAdaptor(te, s.getOpposite());

        final Iterator<ItemStack> i = this.waitingToSendFacing.get(s).iterator();
        while (i.hasNext()) {
            ItemStack whatToSend = i.next();
            if (ad != null) {
                final int waiting = whatToSend.getCount();
                final ItemStack result = ad.addItems(whatToSend);
                moved |= result.getCount() != waiting;
                if (!result.isEmpty()) {
                    whatToSend.setCount(result.getCount());
                    whatToSend.setTagCompound(result.getTagCompound());
                } else {
                    i.remove();
                }
            }
        }

        if (this.waitingToSendFacing.get(s).isEmpty()) {
            this.waitingToSendFacing.remove(s);
        }
        return moved;
    }

    private boolean insertWaiting(final EnumFacing s, final MEStorage inv) {
        boolean moved = false;
        final Iterator<ItemStack> i = this.waitingToSendFacing.get(s).iterator();
        while (i.hasNext()) {
            ItemStack whatToSend = i.next();
            final AEItemKey what = AEItemKey.of(whatToSend);
            final long inserted = inv.insert(what, whatToSend.getCount(), Actionable.MODULATE, this.mySource);
            moved |= inserted > 0;
            if (inserted >= whatToSend.getCount()) {
                i.remove();
            } else {
                whatToSend.setCount((int) (whatToSend.getCount() - inserted));
            }
        }
        if (this.waitingToSendFacing.get(s).isEmpty()) {
            this.waitingToSendFacing.remove(s);
        }
        return moved;
    }

    private boolean updateStorage() {
        boolean didSomething = false;

        for (int x = 0; x < NUMBER_OF_STORAGE_SLOTS; x++) {
            if (this.requireWork[x] != null) {
                didSomething = this.usePlan(x, this.requireWork[x]) || didSomething;
            }
        }

        return didSomething;
    }

    private boolean usePlan(final int x, final GenericStack itemStack) {
        this.isWorking = x;

        boolean changed = false;
        try {
            this.destination = this.gridProxy.getStorage().getInventory();
            final IEnergySource src = this.gridProxy.getEnergy();

            final AEKey what = itemStack.what();

            if (itemStack.amount() < 0) {
                // Unwanted: push it back into the network, then take it out of the slot. Straight slot
                // operations now, where this used to go through an InventoryAdaptor and therefore could
                // only ever move items.
                final long toStore = -itemStack.amount();

                if (this.storage.extract(x, what, toStore, Actionable.SIMULATE) <= 0) {
                    changed = true;
                    throw new GridAccessException();
                }

                final long insertedAmt = Platform.poweredInsert(src, this.destination, what, toStore, this.interfaceRequestSource);

                if (insertedAmt > 0) {
                    changed = true;
                    if (this.storage.extract(x, what, insertedAmt, Actionable.MODULATE) != insertedAmt) {
                        throw new IllegalStateException("bad attempt at managing inventory. ( removeItems )");
                    }
                }
            }

            if (this.craftingTracker.isBusy(x)) {
                changed = this.handleCrafting(x, itemStack) || changed;
            } else if (itemStack.amount() > 0) {
                // Make sure the plan isn't stale: the slot must still have room for the whole amount.
                if (this.storage.insert(x, what, itemStack.amount(), Actionable.SIMULATE) != itemStack.amount()) {
                    changed = true;
                    throw new GridAccessException();
                }

                final long acquired = Platform.poweredExtraction(src, this.destination, what, itemStack.amount(), this.interfaceRequestSource);
                if (acquired > 0) {
                    changed = true;
                    if (this.storage.insert(x, what, acquired, Actionable.MODULATE) != acquired) {
                        throw new IllegalStateException("bad attempt at managing inventory. ( addItems )");
                    }
                } else if (this.gridProxy.getCrafting().isCraftable(what)) {
                    changed = this.handleCrafting(x, itemStack) || changed;
                }
            }
            // else wtf?
        } catch (final GridAccessException e) {
            // :P
        }

        if (changed) {
            this.updatePlan(x);
        }

        this.isWorking = -1;
        return changed;
    }

    /** Orders what the slot lacks, of any key type the slot holds - a fluid as well as an item. */
    private boolean handleCrafting(final int x, final GenericStack itemStack) {
        try {
            if (this.isInstalled(CardTraits.CRAFTING) && itemStack != null) {
                final boolean ordered = this.craftingTracker.handleCrafting(x, itemStack.amount(), itemStack.what(),
                        () -> this.storage.insert(x, itemStack.what(), itemStack.amount(), Actionable.SIMULATE) == itemStack.amount(),
                        this.iHost.getTileEntity().getWorld(), this.gridProxy.getGrid(), this.gridProxy.getCrafting(), this.mySource);
                if (ordered) {
                    this.markForSaving();
                }
                return ordered;
            }
        } catch (final GridAccessException e) {
            // :P
        }

        return false;
    }

    @Override
    public int getInstalledUpgrades(final ItemStack upgradeCard) {
        if (this.upgrades == null) {
            return 0;
        }
        return this.upgrades.getInstalledUpgrades(upgradeCard);
    }

    @Override
    public int getInstalledPoints(final CardTrait trait) {
        return this.upgrades == null ? 0 : this.upgrades.getInstalledPoints(trait);
    }

    @Override
    public TileEntity getTile() {
        return (TileEntity) (this.iHost instanceof TileEntity ? this.iHost : null);
    }

    /**
     * The MEStorage view of this interface: the interface's own storage slots while it has a config
     * (whitelist mode), or the whole network otherwise.
     */
    public MEStorage getInventory() {
        if (this.hasConfig()) {
            if (resetConfigCache) {
                resetConfigCache = false;
                configCachedHandler = new InterfaceInventory(this);
            }
            return configCachedHandler;
        }

        return this.networkStorage;
    }

    @Override
    public long insert(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
        return this.getInventory().insert(what, amount, mode, source);
    }

    @Override
    public long extract(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
        return this.getInventory().extract(what, amount, mode, source);
    }

    @Override
    public void getAvailableStacks(final KeyCounter out) {
        this.getInventory().getAvailableStacks(out);
    }

    @Override
    public ITextComponent getDescription() {
        return this.getInventory().getDescription();
    }

    private boolean hasConfig() {
        return this.hasConfig;
    }

    @Override
    public IItemHandler getInventoryByName(final String name) {
        if (name.equals("storage")) {
            return this.storageItems;
        }

        if (name.equals("patterns")) {
            return this.patterns;
        }

        if (name.equals("config")) {
            return this.config;
        }

        if (name.equals("upgrades")) {
            return this.upgrades;
        }

        return null;
    }

    public IItemHandler getStorage() {
        return this.storageItems;
    }

    /**
     * The stock itself, of every key type. {@link #getStorage()} is the item-only view kept for the
     * neighbours that speak {@code IItemHandler}.
     */
    public GenericStackInv getStorageInv() {
        return this.storage;
    }

    /**
     * What the interface's own GUI shows: every slot, with a non-item key drawn as a placeholder that cannot
     * be picked up. Without this a stocked fluid would simply be invisible.
     */
    public IItemHandler getStorageForDisplay() {
        return new GenericStackDisplayHandler(this.storage);
    }

    @Override
    public IConfigManager getConfigManager() {
        return this.cm;
    }

    @Override
    public void updateSetting(final IConfigManager manager, final Enum settingName, final Enum newValue) {
        if (!this.isInstalled(CardTraits.CRAFTING)) {
            this.cancelCrafting();
        }

        // The wait the old mode set (a pulse, a result) is not the new mode's to keep.
        if (settingName == Settings.UNLOCK) {
            resetCraftingLock();
        }

        this.iHost.saveChanges();
    }

    private void cancelCrafting() {
        this.craftingTracker.cancel();
    }

    public MEStorage getMonitorable(final IActionSource src, final MEStorage myInterface) {
        if (Platform.canAccess(this.gridProxy, src)) {
            return myInterface;
        }

        if (this.restrictedView == null) {
            this.restrictedView = new InterfaceInventory(this);
        }
        return this.restrictedView;
    }

    /**
     * Whether what the machine shows on this face still holds something. A sided machine also shows slots it never
     * lets anything into or out of from here - IC2's upgrades - and those would leave it busy for good.
     */
    public static boolean invIsBlocked(InventoryAdaptor inv, TileEntity te, EnumFacing face) {
        if (te instanceof ISidedInventory sided
                && te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face) instanceof SidedInvWrapper) {
            for (int slot : sided.getSlotsForFace(face)) {
                ItemStack stack = sided.getStackInSlot(slot);
                if (!stack.isEmpty() && (sided.canInsertItem(slot, stack, face) || sided.canExtractItem(slot, stack, face))) {
                    return true;
                }
            }
            return false;
        }
        return inv.containsItems();
    }

    @Override
    public boolean isFakeCrafting() {
        return this.isInstalled(CardTraits.FAKE_CRAFTING);
    }

    /**
     * Room aside. Any interface runs a processing pattern; a crafting one needs a machine that takes plans,
     * which is the only route from a network to our own molecular assembler.
     */
    public boolean canAcceptPattern(@Nullable final ICraftingPatternDetails details) {
        if (details == null) {
            return false;
        }

        return !details.needsMachine() || this.acceptingFace(details) != null;
    }

    /**
     * Named after the machine that would run this pattern, not after whichever neighbour comes first - an
     * interface working on all six sides is otherwise listed as the furnace while the assembler is the reason
     * it takes the pattern at all.
     */
    public MachineIdentity identifyFor(@Nullable final ICraftingPatternDetails details) {
        if (details == null || !details.needsMachine()) {
            return this.getMachineIdentity();
        }

        final EnumFacing face = this.acceptingFace(details);
        if (face == null) {
            return this.getMachineIdentity();
        }

        return this.named(this.identifyAt(face));
    }

    /** What stands on one particular side, by the same rules the plain naming uses. */
    private MachineIdentity identifyAt(final EnumFacing face) {
        final TileEntity tile = this.iHost.getTileEntity();
        final World w = tile.getWorld();

        // A tunnel answers for the machines behind it, or three of them all read "P2P Tunnel".
        final ICraftingMachine cm = ICraftingMachine.of(loadedNeighbour(w, tile.getPos().offset(face)),
                face.getOpposite());
        if (cm instanceof PartP2PInterface) {
            final MachineIdentity remote = ((PartP2PInterface) cm).getRemoteMachineIdentity();
            if (remote != MachineIdentity.NOTHING) {
                return remote;
            }
        }

        final MachineIdentity identity = identifyMachine(w, tile.getPos(), face);
        return identity == MachineIdentity.NOTHING ? this.identifyNeighbour() : identity;
    }

    /**
     * The first side with a machine that would take the plan, or null. The same questions
     * {@link #pushPattern} asks of a face when the time comes, asked of every face in advance.
     */
    @Nullable
    private EnumFacing acceptingFace(final ICraftingPatternDetails details) {
        final TileEntity tile = this.iHost.getTileEntity();
        final World w = tile.getWorld();
        final boolean fabricated = details.canSubstituteFluids();

        for (final EnumFacing s : this.iHost.getTargets()) {
            final ICraftingMachine cm = ICraftingMachine.of(loadedNeighbour(w, tile.getPos().offset(s)), s.getOpposite());

            if (cm == null || !cm.acceptsPlans() || !cm.canRun(details)
                    || (fabricated && !cm.acceptsFabricatedContainers())) {
                continue;
            }

            // A tunnel says yes on behalf of its outputs without looking at them.
            if (cm instanceof PartP2PInterface && !((PartP2PInterface) cm).hasPlanTakingOutput(details)) {
                continue;
            }

            return s;
        }

        return null;
    }

    @Override
    public boolean pushPattern(final ICraftingPatternDetails patternDetails, final InventoryCrafting table) {
        return this.pushPattern(patternDetails, table, EMPTY_EXTRAS);
    }

    @Override
    public boolean pushPattern(final ICraftingPatternDetails patternDetails, final InventoryCrafting table,
            final GenericStack[] extraInputs) {
        this.refusedAsBusy = false;
        final EnumSet<EnumFacing> tried = EnumSet.copyOf(this.visitedFaces);
        if (this.pushPatternToFaces(patternDetails, table, extraInputs)) {
            return true;
        }
        if (tried.isEmpty()) {
            return false;
        }
        // The rotation had only faces left that refused; the ones it already served get their turn now, or a
        // machine that takes several copies a tick would be handed one.
        this.visitedFaces = this.iHost.getTargets();
        this.visitedFaces.removeAll(tried);
        return !this.visitedFaces.isEmpty() && this.pushPatternToFaces(patternDetails, table, extraInputs);
    }

    private boolean pushPatternToFaces(final ICraftingPatternDetails patternDetails, final InventoryCrafting table,
            final GenericStack[] extraInputs) {
        if (this.hasItemsToSend() || this.hasItemsToSendFacing() || !this.pendingExtras.isEmpty() || !this.gridProxy.isActive() || !this.craftingList.contains(patternDetails)) {
            return false;
        }

        final TileEntity tile = this.iHost.getTileEntity();
        final World w = tile.getWorld();

        if (getCraftingLockedReason() != LockCraftingMode.NONE) {
            return false;
        }

        if (this.visitedFaces.isEmpty()) {
            this.visitedFaces = this.iHost.getTargets();
        }

        // The table may be carrying containers this network assembled out of a fluid. Those never existed
        // as items and must not survive the craft, so the only destination allowed to have them is a machine
        // that says it destroys them. Anything else here - a neighbouring network's storage, a plain chest -
        // takes in a real bucket, which would mint one out of water on every craft.
        final boolean fabricated = patternDetails.canSubstituteFluids();

        // Only what this pattern actually pushes, not everything this interface can: a machine holding a
        // coolant no recipe here asks for is not busy with anything.
        final Set<AEKeyType> extraTypes = typesOf(extraInputs);

        // A pattern of fluids or mana alone goes to a tank or a pool, which has no slots to put items in.
        final boolean hasItems = hasItems(table);

        for (final EnumFacing s : visitedFaces) {
            final TileEntity te = loadedNeighbour(w, tile.getPos().offset(s));
            if (te == null) {
                visitedFaces.remove(s);
                continue;
            }

            var mon = te.getCapability(Capabilities.STORAGE_MONITORABLE_ACCESSOR, s.getOpposite());
            // Only a network node is handed the pattern as a network. A condenser also speaks MEStorage but is
            // none, and goes on to the item path below like any other machine.
            final IGridProxyable proxyable = mon == null || fabricated ? null : networkNodeOf(te, s.getOpposite());
            if (proxyable != null) {
                visitedFaces.remove(s);

                try {
                    if (proxyable.getProxy().getGrid() == this.gridProxy.getGrid()) {
                        continue;
                    }

                    MEStorage inv = Platform.canAccess(proxyable.getProxy(), this.mySource) ? mon.getInventory(this.mySource) : null;
                    if (inv != null) {
                        if (this.isBlocking() && !inv.isEmpty()) {
                            continue;
                        } else {
                            var allItemsCanBeInserted = true;
                            for (int x = 0; x < table.getSizeInventory(); x++) {
                                final ItemStack is = table.getStackInSlot(x);
                                if (is.isEmpty()) {
                                    continue;
                                }
                                final AEItemKey what = AEItemKey.of(is);
                                final long inserted = inv.insert(what, is.getCount(), Actionable.SIMULATE, this.mySource);
                                if (inserted != is.getCount()) {
                                    allItemsCanBeInserted = false;
                                    break;
                                }
                            }
                            // A neighbouring network is the one destination that needs no translation: it
                            // speaks MEStorage, so a fluid ingredient goes in exactly like an item does.
                            for (final GenericStack extra : extraInputs) {
                                if (!allItemsCanBeInserted) {
                                    break;
                                }
                                if (inv.insert(extra.what(), extra.amount(), Actionable.SIMULATE, this.mySource) != extra.amount()) {
                                    allItemsCanBeInserted = false;
                                }
                            }

                            if (!allItemsCanBeInserted) {
                                continue;
                            }

                            this.visitedFaces.clear();
                            for (int x = 0; x < table.getSizeInventory(); x++) {
                                final ItemStack is = table.getStackInSlot(x);
                                if (!is.isEmpty()) {
                                    addToSendListFacing(is, s);
                                }
                            }
                            // Straight in rather than through the send queue, which holds ItemStacks. It
                            // was simulated as fitting a moment ago; whatever still does not fit waits.
                            final List<GenericStack> leftovers = new ArrayList<>();
                            for (final GenericStack extra : extraInputs) {
                                final long inserted = inv.insert(extra.what(), extra.amount(), Actionable.MODULATE, this.mySource);
                                if (inserted < extra.amount()) {
                                    leftovers.add(new GenericStack(extra.what(), extra.amount() - inserted));
                                }
                            }
                            this.queueExtras(s, leftovers);
                            onPushPatternSuccess(patternDetails);
                            pushItemsOut(s);
                            this.saveWhatWaits();

                            return true;
                        }
                    }
                } catch (final GridAccessException e) {
                    continue;
                }
                continue;
            }

            // A pattern the network fills containers for goes only to a machine that says it destroys them.
            // The table it gets is complete, but an ordinary machine hands the emptied container back and
            // nothing here can stop it - and since that container was assembled out of a fluid, taking it
            // back would mint a bucket every craft. Note our own molecular assembler arrives here too: this
            // is the only route from an interface to one.
            final ICraftingMachine cm = ICraftingMachine.of(te, s.getOpposite());
            if (cm != null && (!fabricated || cm.acceptsFabricatedContainers())) {
                if (!cm.acceptsPlans()) {
                    this.refusedAsBusy |= refusesAsBusy(cm, patternDetails);
                } else {
                    visitedFaces.remove(s);
                    if (cm.canRun(patternDetails) && cm.pushPattern(patternDetails, table, extraInputs, s.getOpposite())) {
                        // Taking the face out of the rotation spreads consecutive patterns over the machines
                        // around the interface. A tunnel is not one of those machines but the way to many,
                        // and it spreads them itself, so its face has to stay in.
                        if (cm instanceof PartP2PInterface) {
                            this.visitedFaces.clear();
                        }
                        // Blocking on this face is the machine's own, not ours - but it is still blocking,
                        // and the crafting engine has to be told this pattern is worth another try.
                        this.lastRan.put(s, patternDetails);
                        onPushPatternSuccess(patternDetails);
                        return true;
                    }
                    // Asked only now: a tunnel finds the answer by walking every machine behind it, and a
                    // push that went through never needs it.
                    this.refusedAsBusy |= refusesAsBusy(cm, patternDetails);
                    continue;
                }
            }

            InventoryAdaptor ad = InventoryAdaptor.getAdaptor(te, s.getOpposite());
            if ((ad != null || !hasItems) && !fabricated) {
                if (this.isBlocking() && !(this.isSmartBlocking() && this.ranLastOnFace(s, patternDetails))) {
                    if (this.holdsAnyOf(s, extraTypes)) {
                        visitedFaces.remove(s);
                        continue;
                    }

                    IPhantomTile phantomTE;
                    if (Platform.isModLoaded("actuallyadditions") && te instanceof IPhantomTile) {
                        phantomTE = ((IPhantomTile) te);
                        if (phantomTE.hasBoundPosition() && w.isBlockLoaded(phantomTE.getBoundPosition())) {
                            TileEntity phantom = w.getTileEntity(phantomTE.getBoundPosition());
                            if (NonBlockingItems.INSTANCE.getMap().containsKey(w.getBlockState(phantomTE.getBoundPosition()).getBlock().getRegistryName().getNamespace())) {
                                if (isCustomInvBlocking(phantom, s)) {
                                    visitedFaces.remove(s);
                                    continue;
                                }
                            }
                        }
                    } else if (NonBlockingItems.INSTANCE.getMap().containsKey(w.getBlockState(tile.getPos().offset(s)).getBlock().getRegistryName().getNamespace())) {
                        if (isCustomInvBlocking(te, s)) {
                            visitedFaces.remove(s);
                            continue;
                        }
                    } else if (ad != null && invIsBlocked(ad, te, s.getOpposite())) {
                        visitedFaces.remove(s);
                        continue;
                    }
                }

                if ((!hasItems || acceptsItems(ad, table)) && this.acceptsExtras(s, extraInputs)) {
                    this.visitedFaces.clear();
                    for (int x = 0; x < table.getSizeInventory(); x++) {
                        final ItemStack is = table.getStackInSlot(x);
                        if (!is.isEmpty()) {
                            addToSendListFacing(is, s);
                        }
                    }
                    this.queueExtras(s, pushExtras(tile, s, extraInputs));
                    this.lastRan.put(s, patternDetails);
                    onPushPatternSuccess(patternDetails);
                    pushItemsOut(s);
                    this.saveWhatWaits();
                    return true;
                }
            }
            visitedFaces.remove(s);
        }
        return false;
    }

    /** A push that went in whole leaves nothing to save, and most do. */
    private void saveWhatWaits() {
        if (this.hasItemsToSendFacing() || !this.pendingExtras.isEmpty()) {
            this.markForSaving();
        }
    }

    @Nullable
    private static IGridProxyable networkNodeOf(final TileEntity te, final EnumFacing side) {
        if (te instanceof IGridProxyable proxyable) {
            return proxyable;
        }
        if (te instanceof IPartHost partHost && partHost.getPart(side) instanceof IGridProxyable proxyable) {
            return proxyable;
        }
        return null;
    }

    public void resetCraftingLock() {
        if (unlockEvent != null) {
            unlockEvent = null;
            unlockStack = null;
            saveChanges();
        }
    }

    private void onPushPatternSuccess(ICraftingPatternDetails pattern) {
        resetCraftingLock();

        LockCraftingMode lockMode = (LockCraftingMode) cm.getSetting(Settings.UNLOCK);
        switch (lockMode) {
            case LOCK_UNTIL_PULSE -> {
                unlockEvent = UnlockCraftingEvent.PULSE;
                saveChanges();
            }
            case LOCK_UNTIL_RESULT -> {
                unlockEvent = UnlockCraftingEvent.RESULT;
                unlockStack = pattern.getPrimaryOutput();
                saveChanges();
            }
        }
    }

    /**
     * Gets if the crafting lock is in effect and why.
     *
     * @return {@link LockCraftingMode#NONE} if the lock isn't in effect
     */
    public LockCraftingMode getCraftingLockedReason() {
        var lockMode = cm.getSetting(Settings.UNLOCK);
        if (lockMode == LockCraftingMode.LOCK_WHILE_LOW && !getRedstoneState()) {
            // Crafting locked by redstone signal
            return LockCraftingMode.LOCK_WHILE_LOW;
        } else if (lockMode == LockCraftingMode.LOCK_WHILE_HIGH && getRedstoneState()) {
            return LockCraftingMode.LOCK_WHILE_HIGH;
        } else if (unlockEvent != null) {
            // Crafting locked by waiting for unlock event
            switch (unlockEvent) {
                case PULSE -> {
                    return LOCK_UNTIL_PULSE;
                }
                case RESULT -> {
                    return LOCK_UNTIL_RESULT;
                }
            }
        }
        return LockCraftingMode.NONE;
    }

    @Override
    public boolean isBusy() {
        boolean busy = false;

        // Waiting ingredients of any type: pushPattern refuses until they are in.
        if (this.hasItemsToSend() || hasItemsToSendFacing() || !this.pendingExtras.isEmpty()) {
            return true;
        }

        if (this.isBlocking()) {
            final EnumSet<EnumFacing> possibleDirections = this.iHost.getTargets();
            final TileEntity tile = this.iHost.getTileEntity();
            final World w = tile.getWorld();

            boolean allAreBusy = true;

            for (final EnumFacing s : possibleDirections) {
                final TileEntity te = loadedNeighbour(w, tile.getPos().offset(s));

                if (te instanceof IInterfaceHost || (te instanceof TileCableBus && ((TileCableBus) te).getPart(s.getOpposite()) instanceof PartInterface)) {
                    try {
                        IInterfaceHost targetTE;
                        if (te instanceof IInterfaceHost) {
                            targetTE = (IInterfaceHost) te;
                        } else {
                            targetTE = (IInterfaceHost) ((TileCableBus) te).getPart(s.getOpposite());
                        }

                        if (targetTE.getInterfaceDuality().sameGrid(this.gridProxy.getGrid())) {
                            continue;
                        } else if (Platform.canAccess(targetTE.getInterfaceDuality().gridProxy, this.mySource)) {
                            IStorageMonitorableAccessor mon = te.getCapability(Capabilities.STORAGE_MONITORABLE_ACCESSOR, s.getOpposite());
                            if (mon != null) {
                                MEStorage inv = mon.getInventory(this.mySource);
                                if (inv != null && inv.isEmpty()) {
                                    allAreBusy = false;
                                    break;
                                }
                            }
                        }
                    } catch (final GridAccessException e) {
                        continue;
                    }
                    continue;
                }

                // A tunnel is only as busy as the machines behind its outputs: one of them still free is
                // what lets the other nineteen keep working while this one drains.
                final ICraftingMachine neighbour = ICraftingMachine.of(te, s.getOpposite());
                if (neighbour instanceof PartP2PInterface) {
                    if (!((PartP2PInterface) neighbour).isBlocked(true)) {
                        allAreBusy = false;
                        break;
                    }
                    continue;
                }

                final InventoryAdaptor ad = InventoryAdaptor.getAdaptor(te, s.getOpposite());
                if (ad != null) {
                    if (Platform.isModLoaded("actuallyadditions") && Platform.GTLoaded && te instanceof IPhantomTile phantomTE) {
                        if (phantomTE.hasBoundPosition() && w.isBlockLoaded(phantomTE.getBoundPosition())) {
                            TileEntity phantom = w.getTileEntity(phantomTE.getBoundPosition());
                            if (NonBlockingItems.INSTANCE.getMap().containsKey(w.getBlockState(phantomTE.getBoundPosition()).getBlock().getRegistryName().getNamespace())) {
                                if (!isCustomInvBlocking(phantom, s) && !this.holdsAnyOf(s, this.pushedTypes)) {
                                    allAreBusy = false;
                                    break;
                                }
                            }
                        }
                    } else if (NonBlockingItems.INSTANCE.getMap().containsKey(w.getBlockState(tile.getPos().offset(s)).getBlock().getRegistryName().getNamespace())) {
                        if (!isCustomInvBlocking(te, s) && !this.holdsAnyOf(s, this.pushedTypes)) {
                            allAreBusy = false;
                            break;
                        }
                    } else {
                        if (!invIsBlocked(ad, te, s.getOpposite()) && !this.holdsAnyOf(s, this.pushedTypes)) {
                            allAreBusy = false;
                            break;
                        }
                    }
                } else if (te != null && this.freeForOtherTypes(this.iHost.getTileEntity(), s)) {
                    allAreBusy = false;
                    break;
                }
            }
            busy = allAreBusy;
        }
        return busy;
    }

    boolean isCustomInvBlocking(TileEntity te, EnumFacing s) {
        BlockingInventoryAdaptor blockingInventoryAdaptor = BlockingInventoryAdaptor.getAdaptor(te, s.getOpposite());
        return invIsCustomBlocking(blockingInventoryAdaptor);
    }

    /**
     * The tile on that block, or null when the block is not loaded: asking would load the chunk, or generate it, and
     * an interface asks every tick it has work and once a tick per crafting CPU that uses it.
     */
    @Nullable
    private static TileEntity loadedNeighbour(final World w, final BlockPos pos) {
        return w.isBlockLoaded(pos) ? w.getTileEntity(pos) : null;
    }

    private boolean sameGrid(final IGrid grid) throws GridAccessException {
        return grid == this.gridProxy.getGrid();
    }

    public BlockingMode getBlockingMode() {
        return (BlockingMode) this.cm.getSetting(Settings.BLOCK);
    }

    public boolean isBlocking() {
        return this.getBlockingMode() != BlockingMode.NO;
    }

    /**
     * Every key type but items among these patterns' ingredients. Items are left out because the item
     * slots are asked about separately, and far more cheaply, by {@link #invIsBlocked}.
     */
    private static Set<AEKeyType> typesOf(final Iterable<ICraftingPatternDetails> patterns) {
        Set<AEKeyType> types = null;

        for (final ICraftingPatternDetails pattern : patterns) {
            for (final GenericStack input : pattern.getInputs()) {
                if (input != null && input.what().getType() != AEKeyType.items()) {
                    if (types == null) {
                        types = new HashSet<>();
                    }
                    types.add(input.what().getType());
                }
            }
        }

        return types == null ? Collections.emptySet() : types;
    }

    public static Set<AEKeyType> typesOf(final GenericStack[] stacks) {
        if (stacks.length == 0) {
            return Collections.emptySet();
        }

        final Set<AEKeyType> types = new HashSet<>(stacks.length);
        for (final GenericStack stack : stacks) {
            types.add(stack.what().getType());
        }
        return types;
    }

    /**
     * Whether the neighbour on this side is holding anything of these types. Blocking used to ask the item
     * adaptor alone, so a machine whose slots were empty but whose tank was full counted as free, and a
     * pattern made of fluids was never blocked by anything.
     * <p>
     * Asked through the same registry a storage bus reads a neighbour with, and named by key type rather
     * than by fluid, so a type an addon registers is covered by this with no code of its own - as long as
     * it registers how to read a neighbour and not only how to push into one.
     */
    private boolean holdsAnyOf(final EnumFacing side, final Set<AEKeyType> types) {
        return holdsAnyOf(this.iHost.getTileEntity(), side, types);
    }

    /**
     * For a neighbour without item slots - a tank, a mana pool - which {@link #pushPattern} hands a pattern of those
     * types alone: free when it can hold one of the types the patterns here push, and none of them is in it.
     *
     * @param self the block pushing: the interface, or an interface tunnel's output that stands in for it
     */
    public boolean freeForOtherTypes(final TileEntity self, final EnumFacing side) {
        if (this.pushedTypes.isEmpty()) {
            return false;
        }

        final Map<AEKeyType, ExternalStorageStrategy> strategies = StackWorldBehaviors
                .createExternalStorageStrategies(self.getWorld(), self.getPos().offset(side), side.getOpposite());

        boolean takesTypes = false;
        for (final AEKeyType type : this.pushedTypes) {
            final ExternalStorageStrategy strategy = strategies.get(type);
            final MEStorage storage = strategy == null ? null : strategy.createWrapper(false, () -> {
            });
            if (storage == null) {
                continue;
            }
            if (!storage.isEmpty()) {
                return false;
            }
            takesTypes = true;
        }
        return takesTypes;
    }

    /** The same for a block pushing from {@code self}, which an interface tunnel's output does too. */
    public static boolean holdsAnyOf(final TileEntity self, final EnumFacing side, final Set<AEKeyType> types) {
        if (types.isEmpty()) {
            return false;
        }

        final Map<AEKeyType, ExternalStorageStrategy> strategies = StackWorldBehaviors
                .createExternalStorageStrategies(self.getWorld(), self.getPos().offset(side), side.getOpposite());

        for (final AEKeyType type : types) {
            final ExternalStorageStrategy strategy = strategies.get(type);
            if (strategy == null) {
                continue;
            }

            final MEStorage storage = strategy.createWrapper(false, () -> {
            });
            if (storage != null && !storage.getAvailableStacks().isEmpty()) {
                return true;
            }
        }

        return false;
    }

    public boolean isSmartBlocking() {
        return this.getBlockingMode() == BlockingMode.SMART;
    }

    /**
     * Whether this face was the one handed this pattern last, and so has a machine part way through the
     * very recipe being offered - which has room for another helping of it. Kept per face because an
     * interface looks at up to six machines, and the one running this recipe is not the one that must not
     * be handed a second.
     * <p>
     * The hash is the gate and the comparison is the answer: a hash is four bytes of a pattern, two of them
     * can collide, and here that would mean the wrong recipe going into a busy machine, silently.
     */
    public boolean refusedAsBusy() {
        return this.refusedAsBusy;
    }

    /** Whether a refusal from this machine is a busy one. A tunnel answers canRun for a plain block too, whose
     * refusal is the expensive kind. */
    private static boolean refusesAsBusy(final ICraftingMachine cm, final ICraftingPatternDetails patternDetails) {
        return cm instanceof PartP2PInterface
                ? ((PartP2PInterface) cm).hasMachineFor(patternDetails)
                : cm.canRun(patternDetails);
    }

    private boolean ranLastOnFace(final EnumFacing side, final ICraftingPatternDetails pattern) {
        final ICraftingPatternDetails last = this.lastRan.get(side);
        return last != null && last.hashCode() == pattern.hashCode() && last.equals(pattern);
    }

    /**
     * Whether any face would, which is as much as the crafting engine needs to know: it only decides
     * whether trying is worth it, and {@link #pushPattern} settles which face actually takes the pattern.
     */
    public boolean acceptsWhileBusy(final ICraftingPatternDetails pattern) {
        if (!this.isSmartBlocking()) {
            return false;
        }

        for (final EnumFacing side : this.lastRan.keySet()) {
            if (this.ranLastOnFace(side, pattern)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the block on {@code side} would take every non-item ingredient, right now and in full.
     * <p>
     * Uses the export strategy registered for each key's own type - the same layer an export bus pushes
     * through - so a fluid ingredient reaches the neighbour's tank without this class knowing what a tank
     * is, and a key type an addon registers works the moment it registers a strategy.
     */
    private boolean acceptsExtras(final EnumFacing side, final GenericStack[] extraInputs) {
        return acceptsExtras(this.iHost.getTileEntity(), side, extraInputs);
    }

    public static boolean acceptsExtras(final TileEntity self, final EnumFacing side, final GenericStack[] extraInputs) {
        if (extraInputs.length == 0) {
            return true;
        }

        // The same key twice has to fit as its sum.
        final Map<AEKey, Long> wanted = new LinkedHashMap<>();
        for (final GenericStack extra : extraInputs) {
            wanted.merge(extra.what(), extra.amount(), Long::sum);
        }

        final List<StackExportStrategy> export = getExportStrategies(self, side);
        for (final Map.Entry<AEKey, Long> extra : wanted.entrySet()) {
            final GenericStack stack = new GenericStack(extra.getKey(), extra.getValue());
            if (pushThrough(export, stack, Actionable.SIMULATE) != stack.amount()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Pushes every non-item ingredient into the block on {@code side}.
     *
     * @return what did not go in, to be pushed again later: two fluids that each fit an empty tank alone do not
     *         fit it together, and nothing can say so before the first is in
     */
    public static List<GenericStack> pushExtras(final TileEntity self, final EnumFacing side,
            final GenericStack[] extraInputs) {
        if (extraInputs.length == 0) {
            return Collections.emptyList();
        }

        final List<StackExportStrategy> export = getExportStrategies(self, side);
        final List<GenericStack> leftovers = new ArrayList<>();
        for (final GenericStack extra : extraInputs) {
            final long pushed = pushThrough(export, extra, Actionable.MODULATE);
            if (pushed < extra.amount()) {
                leftovers.add(new GenericStack(extra.what(), extra.amount() - pushed));
            }
        }
        return leftovers;
    }

    static long pushThrough(final List<StackExportStrategy> strategies, final GenericStack what,
            final Actionable mode) {
        long pushed = 0;
        for (final StackExportStrategy strategy : strategies) {
            pushed += strategy.push(what.what(), what.amount() - pushed, mode);
            if (pushed >= what.amount()) {
                break;
            }
        }
        return pushed;
    }

    private void queueExtras(final EnumFacing side, final List<GenericStack> leftovers) {
        if (leftovers.isEmpty()) {
            return;
        }
        this.pendingExtras.computeIfAbsent(side, k -> new PendingExtras()).addAll(leftovers);
        try {
            this.gridProxy.getTick().wakeDevice(this.gridProxy.getNode());
        } catch (final GridAccessException e) {
            // :P
        }
    }

    /** The waiting non-item ingredients of one face, into the machine there or the network it pushed them to. */
    private boolean pushExtrasOut(final EnumFacing s) {
        final PendingExtras extras = this.pendingExtras.get(s);
        if (extras == null) {
            return false;
        }

        final TileEntity tile = this.iHost.getTileEntity();
        final TileEntity te = loadedNeighbour(tile.getWorld(), tile.getPos().offset(s));
        if (te == null) {
            return false;
        }

        boolean moved = false;
        final var mon = te.getCapability(Capabilities.STORAGE_MONITORABLE_ACCESSOR, s.getOpposite());
        final IGridProxyable proxyable = mon == null ? null : networkNodeOf(te, s.getOpposite());
        if (proxyable != null) {
            try {
                if (proxyable.getProxy().getGrid() != this.gridProxy.getGrid() && Platform.canAccess(proxyable.getProxy(), this.mySource)) {
                    final MEStorage inv = mon.getInventory(this.mySource);
                    if (inv != null) {
                        moved = extras.insert(inv, this.mySource);
                    }
                }
            } catch (final GridAccessException e) {
                return false;
            }
        } else {
            moved = extras.push(tile, s);
        }

        if (extras.isEmpty()) {
            this.pendingExtras.remove(s);
        }
        return moved;
    }

    /**
     * Built per push rather than cached: the neighbour may have been replaced since the last one, and a
     * strategy holds the position and side it was created for.
     */
    static List<StackExportStrategy> getExportStrategies(final TileEntity self, final EnumFacing side) {
        return StackWorldBehaviors.createExportStrategies(self.getWorld(), self.getPos().offset(side),
                side.getOpposite());
    }

    private static boolean hasItems(final InventoryCrafting table) {
        for (int x = 0; x < table.getSizeInventory(); x++) {
            if (!table.getStackInSlot(x).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public static boolean acceptsItems(final InventoryAdaptor ad, final InventoryCrafting table) {
        for (int x = 0; x < table.getSizeInventory(); x++) {
            final ItemStack is = table.getStackInSlot(x);
            if (is.isEmpty()) {
                continue;
            }

            if (!ad.simulateAdd(is).isEmpty()) {
                return false;
            }
        }

        return true;
    }

    @Override
    public void provideCrafting(final ICraftingProviderHelper craftingTracker) {
        if (this.gridProxy.isActive() && this.craftingList != null) {
            for (final ICraftingPatternDetails details : this.craftingList) {
                details.setPriority(this.priority);
                craftingTracker.addCraftingOption(this, details);
            }
        }
    }

    public void addDrops(final List<ItemStack> drops) {
        if (this.waitingToSend != null) {
            for (final ItemStack is : this.waitingToSend) {
                if (!is.isEmpty()) {
                    drops.add(is);
                }
            }
        }

        if (this.waitingToSendFacing != null) {
            for (List<ItemStack> itemList : waitingToSendFacing.values()) {
                for (final ItemStack is : itemList) {
                    if (!is.isEmpty()) {
                        drops.add(is);
                    }
                }
            }
        }

        for (final ItemStack is : this.upgrades) {
            if (!is.isEmpty()) {
                drops.add(is);
            }
        }

        // Only the item slots can be dropped on the floor; a fluid has nowhere to land. The network keeps
        // the rest, which is also what happens when a fluid interface is broken.
        for (int slot = 0; slot < this.storageItems.getSlots(); slot++) {
            ItemStack is = this.storageItems.getStackInSlot(slot);
            if (!is.isEmpty()) {
                is = is.copy();
                final int maxStackSize = is.getMaxStackSize();
                while (is.getCount() > maxStackSize) {
                    final ItemStack portionedStack = is.copy();
                    portionedStack.setCount(maxStackSize);
                    is.shrink(maxStackSize);
                    drops.add(portionedStack);
                }
                drops.add(is);
            }
        }

        for (final ItemStack is : this.patterns) {
            if (!is.isEmpty()) {
                drops.add(is);
            }
        }
    }

    public IUpgradeableHost getHost() {
        if (this.getPart() instanceof IUpgradeableHost) {
            return (IUpgradeableHost) this.getPart();
        }
        if (this.getTile() instanceof IUpgradeableHost) {
            return (IUpgradeableHost) this.getTile();
        }
        return null;
    }

    private IPart getPart() {
        return (IPart) (this.iHost instanceof IPart ? this.iHost : null);
    }

    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        return this.craftingTracker.getRequestedJobs();
    }

    public GenericStack injectCraftedItems(final ICraftingLink link, final GenericStack items, final Actionable mode) {
        final int slot = this.craftingTracker.getSlot(link);

        if (items != null && slot >= 0 && slot < this.requireWork.length) {
            final long inserted = this.storage.insert(slot, items.what(), items.amount(), mode);
            if (mode == Actionable.MODULATE) {
                this.updatePlan(slot);
            }
            return inserted >= items.amount() ? null : new GenericStack(items.what(), items.amount() - inserted);
        }

        return items;
    }

    public void jobStateChange(final ICraftingLink link) {
        this.craftingTracker.jobStateChange(link);
        this.markForSaving();
    }

    /**
     * What this interface stands for in a terminal: the name it is listed under, and the machine it feeds.
     * One scan of the neighbours answers both - the name was always found by looking at that machine's own
     * item, which used to be worked out here and then thrown away.
     */
    public MachineIdentity getMachineIdentity() {
        return this.named(this.identifyNeighbour());
    }

    /** Whatever the player set wins over the machine's own; the rest of the identity stays the machine's. */
    private MachineIdentity named(final MachineIdentity identity) {
        final ICustomNameObject host = (ICustomNameObject) this.iHost;
        final ItemStack icon = this.iHost instanceof ICustomIconObject
                ? ((ICustomIconObject) this.iHost).getCustomIcon()
                : ItemStack.EMPTY;

        if (!host.hasCustomInventoryName() && icon.isEmpty()) {
            return identity;
        }

        return new MachineIdentity(
                host.hasCustomInventoryName() ? host.getCustomInventoryName() : identity.getName(),
                icon.isEmpty() ? identity.getIcon() : icon);
    }

    /** The picture the interface works out for itself, before anything the player set. */
    public ItemStack getDetectedIcon() {
        return this.identifyNeighbour().getIcon();
    }

    /** The first machine standing beside this interface that is worth naming it after. */
    private MachineIdentity identifyNeighbour() {
        final TileEntity hostTile = this.iHost.getTileEntity();
        final World hostWorld = hostTile.getWorld();

        for (final EnumFacing direction : this.iHost.getTargets()) {
            final TileEntity directedTile = loadedNeighbour(hostWorld, hostTile.getPos().offset(direction));

            if (directedTile == null) {
                continue;
            }

            // A P2P tunnel is no machine of its own - it answers for the ones its outputs stand beside.
            final ICraftingMachine neighbour = ICraftingMachine.of(directedTile, direction.getOpposite());
            if (neighbour instanceof PartP2PInterface) {
                final MachineIdentity remote = ((PartP2PInterface) neighbour).getRemoteMachineIdentity();
                if (remote != MachineIdentity.NOTHING) {
                    return remote;
                }
                continue;
            }

            if (directedTile instanceof IInterfaceHost) {
                try {
                    if (((IInterfaceHost) directedTile).getInterfaceDuality().sameGrid(this.gridProxy.getGrid())) {
                        continue;
                    }
                } catch (final GridAccessException e) {
                    continue;
                }
            }

            final MachineIdentity identity = identifyMachine(hostWorld, hostTile.getPos(), direction);
            if (identity != MachineIdentity.NOTHING) {
                return identity;
            }
        }

        return MachineIdentity.NOTHING;
    }

    /**
     * What the machine on the given side of a block calls itself, and the item that pictures it. Split out
     * of the neighbour scan above so a P2P tunnel can name the machines standing beside its outputs by the
     * same rules an interface names the ones standing beside itself.
     */
    public static MachineIdentity identifyMachine(final World hostWorld, final BlockPos hostPos, final EnumFacing direction) {
        final BlockPos targ = hostPos.offset(direction);
        final TileEntity directedTile = loadedNeighbour(hostWorld, targ);

        if (directedTile == null) {
            return MachineIdentity.NOTHING;
        }

        final InventoryAdaptor adaptor = InventoryAdaptor.getAdaptor(directedTile, direction.getOpposite());
        if (ICraftingMachine.of(directedTile, direction.getOpposite()) != null || adaptor != null) {
            if (adaptor != null && !adaptor.hasSlots()) {
                return MachineIdentity.NOTHING;
            }

            final IBlockState directedBlockState = hostWorld.getBlockState(targ);
            final Block directedBlock = directedBlockState.getBlock();
            ItemStack what = new ItemStack(directedBlock, 1, directedBlock.getMetaFromState(directedBlockState));

            if (Platform.GTLoaded && directedBlock instanceof BlockMachine) {
                MetaTileEntity metaTileEntity = Platform.getMetaTileEntity(directedTile.getWorld(), directedTile.getPos());
                if (metaTileEntity != null) {
                    // A GregTech machine is a meta tile entity: the block it sits in is one shared item
                    // for every machine there is, so the picture has to come from the entity itself.
                    final ItemStack machineStack = metaTileEntity.getStackForm();
                    return new MachineIdentity(metaTileEntity.getMetaFullName(),
                            machineStack.isEmpty() ? what : machineStack);
                }
            }

            try {
                Vec3d from = new Vec3d(hostPos.getX() + 0.5, hostPos.getY() + 0.5, hostPos.getZ() + 0.5);
                from = from.add(direction.getXOffset() * 0.501, direction.getYOffset() * 0.501, direction.getZOffset() * 0.501);
                final Vec3d to = from.add(direction.getXOffset(), direction.getYOffset(), direction.getZOffset());
                final RayTraceResult mop = hostWorld.rayTraceBlocks(from, to, true);
                if (mop != null && !BAD_BLOCKS.contains(directedBlock)) {
                    if (mop.getBlockPos().equals(directedTile.getPos())) {
                        final ItemStack g = directedBlock.getPickBlock(directedBlockState, mop, hostWorld, directedTile.getPos(), null);
                        if (!g.isEmpty()) {
                            what = g;
                        }
                    }
                }
            } catch (final Throwable t) {
                BAD_BLOCKS.add(directedBlock); // nope!
            }

            if (what.getItem() != Items.AIR) {
                /* getTranslationKey() and getUnlocalizedNameInefficiently() have different return values in some mod
                 * For the Thermal Expansion
                 * getTranslationKey() returns complete key ending with ".name".
                 * getUnlocalizedNameInefficiently() returns localized name
                 * Because CoFH Core overrides method getTranslationKey()
                 */
                return new MachineIdentity(what.getItem().getTranslationKey(what), what);
            }

            final Item item = Item.getItemFromBlock(directedBlock);
            if (item == Items.AIR) {
                return new MachineIdentity(directedBlock.getTranslationKey(), what);
            }
        }

        return MachineIdentity.NOTHING;
    }

    public String getTermName() {
        return this.getMachineIdentity().getName();
    }

    @Override
    public DimensionalCoord getMachineLocation() {
        return this.getLocation();
    }

    public long getSortValue() {
        final TileEntity te = this.iHost.getTileEntity();
        return ((long) te.getPos().getZ() << 24) ^ ((long) te.getPos().getX() << 8) ^ te.getPos().getY();
    }

    public void initialize() {
        this.updateCraftingList();
    }

    public int getPriority() {
        return this.priority;
    }

    @Override
    public int getCraftPriority() {
        return this.craftPriority;
    }

    @Override
    public void setCraftPriority(final int priority) {
        this.craftPriority = priority;
        this.iHost.saveChanges();
    }

    public void setPriority(final int newValue) {
        this.priority = newValue;
        this.iHost.saveChanges();

        try {
            this.gridProxy.getGrid().postEvent(new MENetworkCraftingPatternChange(this, this.gridProxy.getNode()));
        } catch (final GridAccessException e) {
            // :P
        }
    }

    public boolean hasCapability(Capability<?> capabilityClass, EnumFacing facing) {
        return GenericInventoryAdapters.isRegistered(capabilityClass)
                || capabilityClass == Capabilities.STORAGE_MONITORABLE_ACCESSOR;
    }

    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capabilityClass, EnumFacing facing) {
        if (capabilityClass == Capabilities.STORAGE_MONITORABLE_ACCESSOR) {
            return (T) this.accessor;
        }
        // One stock, seen as items, as tanks, or as whatever an addon registered a view for - which is what
        // makes a separate interface per key type unnecessary. Each view is built once and kept: a pipe asks
        // its neighbours for a handler every tick, on every side.
        if (capabilityClass == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return (T) this.returnedItems();
        }
        if (capabilityClass == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            return (T) this.returnedFluids();
        }
        return this.adapters.get(capabilityClass);
    }

    public void updateRedstoneState() {
        // A pulse is the rising edge: read afresh, compared with what was read last. The falling edge, or any other
        // block changing beside a powered interface, must not unlock it again.
        final boolean wasHigh = redstoneState == YesNo.YES;
        redstoneState = YesNo.UNDECIDED;
        if (cm.getSetting(Settings.UNLOCK) == LOCK_UNTIL_PULSE && getRedstoneState() && !wasHigh
                && unlockEvent == UnlockCraftingEvent.PULSE) {
            unlockEvent = null; // Unlocked!
        }
        saveChanges(); // In any case, this needs to be changed since the state is now outdated
    }

    /**
     * @return Null if {@linkplain #getCraftingLockedReason()} is not {@link LockCraftingMode#LOCK_UNTIL_RESULT}.
     */
    @Nullable
    public GenericStack getUnlockStack() {
        return unlockStack;
    }

    public void onStackReturnedToNetwork(GenericStack stack) {
        if (unlockEvent != UnlockCraftingEvent.RESULT) {
            return; // If we're not waiting for the result, we don't care
        }

        if (unlockStack == null) {
            // Actually an error state...
            AELog.error("MEInterface was waiting for RESULT, but no result was set");
            unlockEvent = null;
        } else if (stack != null && unlockStack.what().equals(stack.what())) {
            var remainingAmount = unlockStack.amount() - stack.amount();
            if (remainingAmount <= 0) {
                unlockEvent = null;
                unlockStack = null;
            } else {
                unlockStack = new GenericStack(unlockStack.what(), remainingAmount);
            }
            saveChanges();
        }
    }

    /**
     * What a machine pushes into the interface, told to {@link #onStackReturnedToNetwork}: "lock until the result
     * returns" waits for exactly this. The stock that replaced the old AppEngNetworkInventory says nothing about
     * where an addition came from, so it is caught here, at the handlers the neighbours are given.
     */
    private final class ReturnedItems implements IItemHandlerModifiable {
        private final IItemHandler inner;

        private ReturnedItems(final IItemHandler inner) {
            this.inner = inner;
        }

        @Override
        public ItemStack insertItem(final int slot, final ItemStack stack, final boolean simulate) {
            final ItemStack rest = this.inner.insertItem(slot, stack, simulate);
            if (!simulate && unlockEvent == UnlockCraftingEvent.RESULT) {
                final int inserted = stack.getCount() - rest.getCount();
                if (inserted > 0) {
                    onStackReturnedToNetwork(new GenericStack(AEItemKey.of(stack), inserted));
                }
            }
            return rest;
        }

        @Override
        public void setStackInSlot(final int slot, final ItemStack stack) {
            if (this.inner instanceof IItemHandlerModifiable modifiable) {
                modifiable.setStackInSlot(slot, stack);
            }
        }

        @Override
        public int getSlots() {
            return this.inner.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(final int slot) {
            return this.inner.getStackInSlot(slot);
        }

        @Override
        public ItemStack extractItem(final int slot, final int amount, final boolean simulate) {
            return this.inner.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(final int slot) {
            return this.inner.getSlotLimit(slot);
        }
    }

    /** {@link ReturnedItems} for fluids. */
    private final class ReturnedFluids implements IFluidHandler {
        private final IFluidHandler inner;

        private ReturnedFluids(final IFluidHandler inner) {
            this.inner = inner;
        }

        @Override
        public int fill(final FluidStack resource, final boolean doFill) {
            final int filled = this.inner.fill(resource, doFill);
            if (doFill && filled > 0 && unlockEvent == UnlockCraftingEvent.RESULT) {
                onStackReturnedToNetwork(new GenericStack(AEFluidKey.of(resource), filled));
            }
            return filled;
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return this.inner.getTankProperties();
        }

        @Nullable
        @Override
        public FluidStack drain(final FluidStack resource, final boolean doDrain) {
            return this.inner.drain(resource, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(final int maxDrain, final boolean doDrain) {
            return this.inner.drain(maxDrain, doDrain);
        }
    }

    private boolean getRedstoneState() {
        if (redstoneState == YesNo.UNDECIDED) {
            var entity = this.iHost.getTileEntity();
            redstoneState = entity.getWorld().getRedstonePowerFromNeighbors(entity.getPos()) > 0
                    ? YesNo.YES
                    : YesNo.NO;
        }
        return redstoneState == YesNo.YES;
    }

    private class InterfaceRequestSource extends MachineSource {
        private final InterfaceRequestContext context;

        public InterfaceRequestSource(IActionHost v) {
            super(v);
            this.context = new InterfaceRequestContext();
        }

        @Override
        public <T> Optional<T> context(Class<T> key) {
            if (key == InterfaceRequestContext.class) {
                return (Optional<T>) Optional.of(this.context);
            }

            return super.context(key);
        }

    }


    private class InterfaceRequestContext implements Comparable<Integer> {

        @Override
        public int compareTo(Integer o) {
            return Integer.compare(DualityInterface.this.priority, o);
        }
    }


    private class InterfaceInventory extends GenericStackInvStorage {

        public InterfaceInventory(final DualityInterface tileInterface) {
            super(tileInterface.storage, (ITextComponent) null);
        }

        /** Named when asked: the name is found by looking at the neighbours, and the view is made far more often. */
        @Override
        public ITextComponent getDescription() {
            return new TextComponentString(DualityInterface.this.getTermName());
        }

        @Override
        public long insert(final AEKey what, final long amount, final Actionable mode, final IActionSource src) {
            final Optional<InterfaceRequestContext> context = src.context(InterfaceRequestContext.class);
            final boolean isInterface = context.isPresent();

            if (isInterface) {
                return 0;
            }

            return super.insert(what, amount, mode, src);
        }

        @Override
        public long extract(final AEKey what, final long amount, final Actionable mode, final IActionSource src) {
            final Optional<InterfaceRequestContext> context = src.context(InterfaceRequestContext.class);
            final boolean hasLowerOrEqualPriority = context.map(c -> c.compareTo(DualityInterface.this.priority) <= 0).orElse(false);

            if (hasLowerOrEqualPriority) {
                return 0;
            }

            return super.extract(what, amount, mode, src);
        }
    }


    private class Accessor implements IStorageMonitorableAccessor {

        @Nullable
        private ReportingStorageView view;

        /**
         * A storage bus of another network reads this. It hears what changes here, the whole network or the
         * interface's own slots, and a new view is handed out when that changes, so the bus counts afresh.
         */
        @Nullable
        @Override
        public MEStorage getInventory(IActionSource src) {
            final MEStorage shown = DualityInterface.this.getMonitorable(src, DualityInterface.this);
            if (shown != DualityInterface.this) {
                return shown;
            }
            final MEStorage source = DualityInterface.this.getInventory();
            if (this.view == null || this.view.getSource() != source) {
                this.view = new ReportingStorageView(source);
            }
            return this.view;
        }

    }

}
