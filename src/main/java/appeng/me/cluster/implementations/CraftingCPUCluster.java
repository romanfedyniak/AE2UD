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

package appeng.me.cluster.implementations;


import appeng.api.config.Actionable;
import appeng.api.config.CpuSelectionMode;
import appeng.api.config.FuzzyMode;
import appeng.api.config.PowerMultiplier;
import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.*;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.events.MENetworkCraftingCpuChange;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.util.WorldCoord;
import appeng.container.ContainerNull;
import appeng.core.AEConfig;
import appeng.core.AELog;
import appeng.core.AppEng;
import appeng.core.features.AEFeature;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.PacketCraftingToast;
import appeng.crafting.*;
import appeng.helpers.PatternHelper;
import appeng.me.cache.CraftingGridCache;
import appeng.me.cluster.IAECluster;
import appeng.me.helpers.MachineSource;
import appeng.me.helpers.PlayerSource;
import appeng.tile.crafting.TileCraftingMonitorTile;
import appeng.tile.crafting.TileCraftingTile;
import appeng.util.Platform;
import com.google.common.base.Preconditions;
import com.google.common.math.LongMath;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import java.io.IOException;
import java.util.*;
import java.util.Map.Entry;

import javax.annotation.Nullable;


/**
 * Storage-facing parts of this class (everything that used to speak {@code IAEItemStack}/
 * {@code IItemList}/{@code IMEInventory}/{@code IMEMonitorHandlerReceiver}) have been migrated to
 * {@code AEKey}/{@code GenericStack}/{@code KeyCounter}/{@link MEStorage}. The job-tree math itself
 * ({@code MECraftingInventory}, {@code CraftingJob}, {@code CraftingLink})
 * lives in {@code appeng.crafting}, which is out of this migration's scope and still needs its own
 * pass (see the migration report) — this class calls into it assuming the same mapping applied here
 * (a plain {@link MEStorage}-shaped {@code MECraftingInventory}, {@code GenericStack}-based
 * {@code CraftingJob}/{@code CraftingLink}).
 * <p/>
 * <b>Push notifications (CONTRACT.md §10):</b> the old {@code addListener}/{@code removeListener}/
 * {@code postChange} trio, built on the deleted {@code IBaseMonitor}/{@code IMEMonitorHandlerReceiver} model, is
 * restored here against {@link ICraftingCPUListener} instead — same push behaviour, {@link AEKey}-shaped. The
 * owner rejected replacing this with polling, so {@code ContainerCraftingCPU} (wave 3) must keep subscribing via
 * {@link #addListener}/{@link #removeListener} rather than re-reading state every tick.
 */
public final class CraftingCPUCluster implements IAECluster, ICraftingCPU {

    private static final GenericStack[] EMPTY_EXTRAS = new GenericStack[0];

    private static final String LOG_MARK_AS_COMPLETE = "Completed job for %s.";

    private final WorldCoord min;
    private final WorldCoord max;
    private final int[] usedOps = new int[3];
    private final Map<ICraftingPatternDetails, TaskProgress> tasks = new HashMap<>();
    // INSTANCE sate
    private final List<TileCraftingTile> tiles = new ArrayList<>();
    private final List<TileCraftingTile> storage = new ArrayList<>();
    private final List<TileCraftingMonitorTile> status = new ArrayList<>();
    private final Map<ICraftingCPUListener, Object> listeners = new HashMap<>();
    private final Map<ICraftingPatternDetails, Queue<ICraftingMedium>> visitedMediums = new HashMap<>();
    /** This tick's working copy of {@link #tasks}; a task drops out of it once it is known unworkable. */
    private final List<Entry<ICraftingPatternDetails, TaskProgress>> workableTasks = new ArrayList<>();
    /** What one call of {@link #canCraft} has set aside per key, kept so the call does not build a map each time. */
    private final Map<AEKey, Long> consumedCount = new HashMap<>();
    /** Ticks until a finished job whose leftovers the network would not take tries storing them again. */
    private int storeRetry;
    /** Mediums already found busy this tick. Cleared every tick, so nothing stays skipped. */
    private final Set<ICraftingMedium> busyMediums = new HashSet<>();
    /**
     * Per pattern, the mediums that turned it away this tick because the machine behind them was at work. Such a
     * refusal is not backed off - the machine may take the next one a tick later - but nothing it is waiting for
     * happens before the tick is over, and a tunnel walks every machine behind it to give that answer, on every
     * pass the CPU makes over its tasks. Cleared every tick, like {@link #busyMediums}.
     */
    private final Map<ICraftingPatternDetails, Set<ICraftingMedium>> busyRefusals = new HashMap<>();
    /** Per pattern and medium: {@code {interval, earliest tick to try again}}. See {@link #backedOff}. */
    private final Map<ICraftingPatternDetails, Map<ICraftingMedium, long[]>> pushBackoff = new HashMap<>();
    /**
     * Per pattern, a table laid out from the CPU's inventory but not yet drawn from it. A table no medium takes
     * used to be drawn, refused and put back on every tick the machines were busy, making a fresh stack for
     * every ingredient each time; this one is drawn only when a medium takes it, and offered again while what it
     * holds is still in the inventory. See {@link #draft}.
     */
    private final Map<ICraftingPatternDetails, Draft> drafts = new HashMap<>();
    /**
     * Per key, one craft's worth for a task still to run that eats it and makes more of it back (a crucible's
     * salis mundus). Kept from every other task, or the seed the loop starts from goes into the first craft that
     * wants one and the loop never turns. Worked out once a tick, see {@link #keepSeeds}.
     */
    private final Map<AEKey, Long> seedKept = new HashMap<>();
    private ICraftingLink myLastLink;
    private String myName = "";
    private boolean isDestroyed = false;
    /** Let go of its blocks with the job kept: see {@link #detach}. */
    private boolean isDetached = false;
    /**
     * crafting job info
     */
    private MECraftingInventory inventory = new MECraftingInventory();
    private GenericStack finalOutput;
    /**
     * How much the job was submitted for. {@link #finalOutput} counts down to zero as the job delivers, so
     * by the time {@link #completeJob()} runs it no longer knows what was asked for.
     */
    private long requestedAmount;
    private boolean waiting = false;
    private KeyCounter waitingFor = new KeyCounter();
    /**
     * The share of {@link #waitingFor} that nothing in the network is making: a level emitter's promise,
     * or what a job started in {@link appeng.api.config.CraftingMode#IGNORE_MISSING} was short of. Kept
     * apart only so the crafting status can say the cpu is waiting for these rather than crafting them.
     */
    private KeyCounter promised = new KeyCounter();
    private long availableStorage = 0;
    /**
     * The tools this job holds, by the key they were reserved as. What comes back from a machine is a worn
     * version of one of these and is claimed rather than let go - see {@link #returningTool(AEKey)}.
     */
    private final Set<AEKey> tools = new HashSet<>();
    /**
     * How many of each tool are out at a machine, by the key in {@link #tools}: only that many coming back are
     * claimed, so a player's own pickaxe put into the network stays theirs.
     */
    private KeyCounter toolsOut = new KeyCounter();
    private MachineSource machineSrc = null;
    private int accelerator = 0;
    private boolean isComplete = true;
    private int remainingOperations;
    private boolean somethingChanged;
    private boolean suspended = false;
    /** Orders this job against the other running ones when they want the same machine. See {@link #setCraftPriority}. */
    private int craftPriority = 0;
    private CpuSelectionMode selectionMode = CpuSelectionMode.ANY;

    private long lastTime;
    private long elapsedTime;
    private long startItemCount;
    private long remainingItemCount;
    private UUID requestingPlayerUUID;
    private String requestingPlayerName;

    public CraftingCPUCluster(final WorldCoord min, final WorldCoord max) {
        this.min = min;
        this.max = max;
    }

    @Override
    public GenericStack getFinalOutput() {
        return finalOutput;
    }

    public boolean isDestroyed() {
        return this.isDestroyed;
    }

    public ICraftingLink getLastCraftingLink() {
        return this.myLastLink;
    }

    public MEStorage getInventory() {
        return this.inventory;
    }

    /**
     * Add a new listener to this CPU's push notifications, be sure to properly {@link #removeListener} when done.
     */
    public void addListener(final ICraftingCPUListener l, final Object verificationToken) {
        this.listeners.put(l, verificationToken);
    }

    /**
     * Remove a previously added listener.
     */
    public void removeListener(final ICraftingCPUListener l) {
        this.listeners.remove(l);
    }

    /**
     * Notifies every still-valid listener that {@code what}'s stored/active/pending amount on this CPU may have
     * changed. See the class javadoc and {@link ICraftingCPUListener} for the contract this restores.
     */
    private void postChange(final AEKey what, final IActionSource src) {
        if (this.listeners.isEmpty()) {
            return;
        }

        final Iterator<Entry<ICraftingCPUListener, Object>> i = this.listeners.entrySet().iterator();
        while (i.hasNext()) {
            final Entry<ICraftingCPUListener, Object> entry = i.next();

            if (entry.getKey().isValid(entry.getValue())) {
                entry.getKey().onCraftingCPUChange(what, src);
            } else {
                i.remove();
            }
        }
    }

    /**
     * Notifies every still-valid listener that this CPU's job ended. Separate from {@link #notifyRequester},
     * which is gated behind the crafting-toast toggle and behind there being an online requester - neither of
     * which should decide whether a terminal's crafting pin learns how the job ended.
     */
    private void postJobFinished(final boolean cancelled) {
        if (this.listeners.isEmpty() || this.finalOutput == null) {
            return;
        }

        final AEKey what = this.finalOutput.what();
        final Iterator<Entry<ICraftingCPUListener, Object>> i = this.listeners.entrySet().iterator();
        while (i.hasNext()) {
            final Entry<ICraftingCPUListener, Object> entry = i.next();

            if (entry.getKey().isValid(entry.getValue())) {
                entry.getKey().onCraftingJobFinished(this, what, cancelled);
            } else {
                i.remove();
            }
        }
    }

    @Override
    public void updateStatus(final boolean updateGrid) {
        for (final TileCraftingTile r : this.tiles) {
            r.updateMeta(true);
        }
    }

    @Override
    public void destroy() {
        if (this.isDestroyed) {
            return;
        }
        this.isDestroyed = true;

        boolean posted = false;

        for (final TileCraftingTile r : this.tiles) {
            final IGridNode n = r.getActionableNode();
            if (n != null && !posted) {
                final IGrid g = n.getGrid();
                if (g != null) {
                    g.postEvent(new MENetworkCraftingCpuChange(n));
                    posted = true;
                }
            }

            r.updateStatus(null);
        }
    }

    /**
     * Lets go of every block without cancelling anything, because part of the CPU is unloading. The job stays
     * with the core: in its chunk's save if the core is the part going away, otherwise written into the core now,
     * where the next formation picks it up as it would after a load.
     */
    public void detach(final TileCraftingTile unloading) {
        if (this.isDestroyed) {
            return;
        }
        this.isDestroyed = true;
        this.isDetached = true;

        final TileCraftingTile core = this.getCore();
        if (core != null && core != unloading && core.getWorld() != null && !core.isInvalid()
                && core.getWorld().isBlockLoaded(core.getPos())) {
            final NBTTagCompound job = new NBTTagCompound();
            this.writeToNBT(job);
            core.setPreviousState(job);
            core.saveChanges();
        }

        boolean posted = false;
        for (final TileCraftingTile r : this.tiles) {
            final IGridNode n = r.getActionableNode();
            if (n != null && !posted && r != unloading) {
                final IGrid g = n.getGrid();
                if (g != null) {
                    g.postEvent(new MENetworkCraftingCpuChange(n));
                    posted = true;
                }
            }

            r.detachFrom(this);
        }
    }

    /** Whether part of this CPU unloaded: the job is kept with the core and goes on once the CPU forms again. */
    public boolean isDetached() {
        return this.isDetached;
    }

    @Override
    public Iterator<IGridHost> getTiles() {
        return (Iterator) this.tiles.iterator();
    }

    void addTile(final TileCraftingTile te) {
        if (this.machineSrc == null || te.isCoreBlock()) {
            this.machineSrc = new MachineSource(te);
        }

        te.setCoreBlock(false);
        te.saveChanges();
        this.tiles.add(0, te);

        if (te.isStorage()) {
            this.availableStorage = LongMath.saturatedAdd(this.availableStorage, te.getStorageBytes());
            this.storage.add(te);
        } else if (te.isStatus()) {
            this.status.add((TileCraftingMonitorTile) te);
        } else if (te.isAccelerator()) {
            this.accelerator += te.getAcceleratorFactor();
        }
    }

    public boolean canAccept(final AEKey input) {
        return !this.isDestroyed && this.waitingFor.get(input) > 0;
    }

    /**
     * Called by {@link CraftingGridCache#insert} when the network storage system is trying to insert
     * {@code what} — this is how a completed (or partially completed) crafting job is detected and
     * finalized. Replaces the old {@code IMEInventoryHandler.injectItems} interception that used to
     * work because this cluster's cache registered itself as a max-priority fake storage cell; see
     * the class javadoc on {@link CraftingGridCache}.
     *
     * @return how much of {@code amount} this job claimed.
     */
    public long injectItems(final AEKey what, final long amount, final Actionable type, final IActionSource src) {
        // A cluster that has let go of its blocks is still listed until the grid's next tick.
        if (this.isDestroyed) {
            return 0;
        }

        return this.settle(what, amount, type, src, true);
    }

    /**
     * Whether this pattern is the one that ends the job, which is the only pattern a medium that settles
     * jobs itself may be given. A job with no player behind it is never one of those - see
     * {@link ICraftingMedium#isFakeCrafting()}.
     */
    private boolean finishesJob(final ICraftingPatternDetails details) {
        if (this.finalOutput == null || this.requestingPlayerUUID == null) {
            return false;
        }

        for (final GenericStack out : details.getCondensedOutputs()) {
            if (out != null && out.what().equals(this.finalOutput.what())) {
                return true;
            }
        }

        return false;
    }

    /**
     * Books an output as having arrived. Everything the job counts - what it is still waiting for, what was
     * promised, the remaining item count, the final output - is settled either way; {@code deliver} says
     * whether the items themselves exist. They do not for a medium that keeps them
     * ({@link ICraftingMedium#isFakeCrafting()}), and nothing is handed to the requester or stored for the
     * next step.
     */
    private long settle(final AEKey what, final long amount, final IActionSource src, final boolean deliver) {
        return this.settle(what, amount, Actionable.MODULATE, src, deliver);
    }

    private long settle(final AEKey what, final long amount, final Actionable type, final IActionSource src, final boolean deliver) {
        // also stop accepting items when the job is complete, i.e. to prevent re-insertion when pushing out
        // items during storeItems
        if (amount <= 0 || this.isComplete) {
            return 0;
        }

        final long waitingAmount = this.waitingFor.get(what);
        if (waitingAmount <= 0) {
            final AEKey tool = deliver && !src.player().isPresent() ? this.returningTool(what) : null;
            if (tool == null) {
                return 0;
            }

            // Not progress, so nothing about the job moves - the tool is simply back where it belongs.
            final long back = Math.min(amount, this.toolsOut.get(tool));
            if (type == Actionable.MODULATE) {
                this.toolsOut.remove(tool, back);
                this.inventory.insert(what, back, Actionable.MODULATE, src);
                this.postChange(what, src);
            }

            return back;
        }

        final long used = Math.min(waitingAmount, amount);

        if (type == Actionable.SIMULATE) {
            return used;
        }

        this.waiting = false;
        this.postChange(what, src);
        this.waitingFor.remove(what, used);
        // Retire the promise first: what arrived is more likely to be the thing nobody was making.
        final long wasPromised = this.promised.get(what);
        if (wasPromised > 0) {
            this.promised.remove(what, Math.min(wasPromised, used));
        }
        // The pre-port code called updateRemainingItemCount(what) here. Without it the counter stays at
        // the job's starting value, so the crafting status tooltip reads "10 / 10" for the whole job and
        // ContainerCraftingCPU's ETA divides by max(1, start - remaining) == 1, making the estimate
        // meaningless as well.
        this.remainingItemCount -= used;
        this.postCraftingStatusChange(what);
        this.markDirty();

        if (this.finalOutput != null && this.finalOutput.what().equals(what)) {
            // A pattern that eats what it makes (a crucible turning 1 gunpowder into 2) feeds the job's next
            // crafts from what comes back: all of it went to the requester, and the job then waited for good
            // on an input it had given away.
            final long kept = deliver ? Math.min(used, this.stillNeeds(what)) : 0;
            if (kept > 0) {
                this.inventory.insert(what, kept, Actionable.MODULATE, src);
            }

            final long toRequester = used - kept;
            long delivered = toRequester;

            if (deliver && this.myLastLink != null && toRequester > 0) {
                final GenericStack leftover = ((CraftingLink) this.myLastLink).injectItems(new GenericStack(what, toRequester), type);
                delivered = toRequester - GenericStack.getStackSizeOrZero(leftover);
            }

            this.finalOutput = new GenericStack(what, this.finalOutput.amount() - toRequester);

            if (this.finalOutput.amount() <= 0) {
                this.completeJob();
            }

            this.updateCPU();

            return kept + delivered;
        }

        return deliver ? this.inventory.insert(what, used, Actionable.MODULATE, src) : used;
    }

    /** How much of {@code what} the crafts still to be pushed take, beyond what the job already holds. */
    private long stillNeeds(final AEKey what) {
        long need = 0;
        for (final Map.Entry<ICraftingPatternDetails, TaskProgress> task : this.tasks.entrySet()) {
            for (final GenericStack input : task.getKey().getPatternInputs().getCondensed()) {
                if (input != null && input.what().equals(what)) {
                    need = LongMath.saturatedAdd(need, LongMath.saturatedMultiply(input.amount(), task.getValue().value));
                }
            }
        }
        return Math.max(0, need - this.inventory.getItemList().get(what));
    }

    private void markDirty() {
        this.getCore().saveChanges();
    }

    /**
     * Tells whichever {@link ICraftingWatcherHost} is interested in {@code what} that its
     * craftable/requested state may have changed.
     */
    private void postCraftingStatusChange(final AEKey what) {
        if (this.getGrid() == null) {
            return;
        }

        final CraftingGridCache sg = this.getGrid().getCache(ICraftingGrid.class);

        for (final CraftingWatcher watcher : sg.getInterestManager().get(what)) {
            watcher.getHost().onRequestChange(sg, what);
        }
    }

    private void completeJob() {
        if (this.myLastLink != null) {
            ((CraftingLink) this.myLastLink).markDone();
        }

        if (AELog.isCraftingLogEnabled() && this.finalOutput != null) {
            AELog.crafting(LOG_MARK_AS_COMPLETE, this.finalOutput.what().getDisplayName());
        }

        // Waiting for can potentially contain items at this point, if the user has a 64xplank->64xbutton processing
        // recipe for example, but only requested 1xbutton. We just ignore the rest since it will be dumped
        // back into the network inventory regardless. For this to work it's important that injectItems in this CPU
        // does not accept any further items if isComplete is true.
        // clear(), not reset(): KeyCounter.reset() zeroes the amounts but KEEPS the keys, and
        // KeyCounter.isEmpty() counts keys rather than amounts. The old IItemList.isEmpty() walked a
        // meaningful iterator that skipped zero-size entries, so resetStatus() did empty it. With reset()
        // here, isBusy() stayed true forever and the CPU was never released - no further job could be
        // submitted until the crafting storage was broken and replaced.
        final List<AEKey> stillWaited = new ArrayList<>(this.waitingFor.keySet());
        this.waitingFor.clear();
        this.promised.clear();
        // A screen only resends what it is told changed.
        for (final AEKey key : stillWaited) {
            this.postChange(key, this.machineSrc);
        }
        // A tool still out belongs to this job; the next one would claim it back from any machine.
        this.tools.clear();
        this.toolsOut.clear();
        // The next job's patterns are other objects, equal to these: kept as keys, every lookup of them would
        // compare the whole pattern NBT, and their queues would still hold this job's machines.
        this.visitedMediums.clear();
        this.drafts.clear();
        this.remainingItemCount = 0;
        this.startItemCount = 0;
        this.lastTime = 0;
        this.elapsedTime = 0;
        this.isComplete = true;

        postJobFinished(false);
        notifyRequester(false);
        fireCraftedEventForRequester();
        this.requestingPlayerUUID = null;
        this.requestingPlayerName = null;
        this.setCraftPriority(0);
    }

    /**
     * Fires {@link PlayerEvent.ItemCraftedEvent} for the player who requested this job, once, for the item
     * they asked for - so achievement and quest mods gated on that event see an autocrafted result the same
     * way they would a hand-crafted one.
     * <p>
     * Deliberately not a copy of upstream AE2's equivalent: upstream fires this per finished pattern under a
     * fixed system identity that belongs to no player and no team, which was verified (against the shipped
     * mod's bytecode) to satisfy no player-gated quest at all. Firing once here, for the real requester, is
     * what actually credits them - at the cost of not firing per intermediate ingredient the way upstream
     * does. Applies to both crafting-mode and processing-mode jobs alike, since a CPU's completed job has no
     * concept of "which pattern shape produced it" once the network has it - only whether a player asked.
     */
    private void fireCraftedEventForRequester() {
        if (!Platform.isServer()) {
            return;
        }
        if (!AEConfig.instance().isFeatureEnabled(AEFeature.AUTOCRAFT_ITEM_CRAFTED_EVENT)) {
            return;
        }
        if (this.requestingPlayerUUID == null || this.finalOutput == null) {
            return;
        }
        if (!(this.finalOutput.what() instanceof AEItemKey itemKey)) {
            // Vanilla's crafted event carries an ItemStack; a fluid or addon key type has no honest one.
            return;
        }

        final EntityPlayer player = AppEng.proxy.getPlayerByUUID(this.requestingPlayerUUID);
        if (!(player instanceof EntityPlayerMP playerMP)) {
            // Offline, or never a real player (a machine-submitted job clears requestingPlayerUUID instead
            // of pointing at one) - nobody to credit, and no fake-player fallback to credit them with.
            return;
        }

        final long amount = this.requestedAmount > 0 ? this.requestedAmount : 1;
        final ItemStack crafted = itemKey.toStack((int) Math.min(amount, Integer.MAX_VALUE));
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(playerMP, crafted, new InventoryCrafting(new ContainerNull(), 1, 1)));
    }

    private void notifyRequester(boolean cancelled) {
        if (!Platform.isServer()) return;
        if (this.requestingPlayerUUID == null) return;
        if (this.finalOutput == null) return;
        if (!AEConfig.instance().isFeatureEnabled(AEFeature.CRAFTING_TOASTS)) return;

        var player = AppEng.proxy.getPlayerByUUID(this.requestingPlayerUUID);
        if (player instanceof EntityPlayerMP playerMP) {
            try {
                // What was asked for, not what is left: finalOutput has been counted down to zero by the
                // time completeJob() calls this, and wrapping a zero-amount stack produced an empty
                // ItemStack - the toast used to show "Air".
                final long amount = this.requestedAmount > 0 ? this.requestedAmount : 1;
                NetworkHandler.instance().sendTo(
                        new PacketCraftingToast(new GenericStack(this.finalOutput.what(), amount), cancelled), playerMP);
            } catch (IOException ignored) {}
        }
    }

    private void updateCPU() {
        GenericStack send = this.finalOutput;

        if (this.finalOutput != null && this.finalOutput.amount() <= 0) {
            send = null;
        }

        for (final TileCraftingMonitorTile t : this.status) {
            t.setJob(send);
        }
    }

    private TileCraftingTile getCore() {
        if (this.machineSrc == null) {
            return null;
        }
        return (TileCraftingTile) this.machineSrc.machine().get();
    }

    private IGrid getGrid() {
        for (final TileCraftingTile r : this.tiles) {
            final IGridNode gn = r.getActionableNode();
            if (gn != null) {
                final IGrid g = gn.getGrid();
                if (g != null) {
                    return r.getActionableNode().getGrid();
                }
            }
        }

        return null;
    }

    private void keepSeeds() {
        this.seedKept.clear();
        for (final Entry<ICraftingPatternDetails, TaskProgress> e : this.tasks.entrySet()) {
            if (e.getValue().value <= 0) {
                continue;
            }
            for (final GenericStack in : e.getKey().getPatternInputs().getCondensed()) {
                if (in != null && madeBy(e.getKey(), in.what()) > in.amount()) {
                    this.seedKept.merge(in.what(), in.amount(), Math::max);
                }
            }
        }
    }

    private static long madeBy(final ICraftingPatternDetails details, final AEKey what) {
        long made = 0;
        for (final GenericStack out : details.getCondensedOutputs()) {
            if (out != null && out.what().equals(what)) {
                made += out.amount();
            }
        }
        return made;
    }

    /** What of a key this pattern has to leave in the CPU: none when it is the loop the seed is kept for. */
    private long keptFrom(final ICraftingPatternDetails details, final AEKey what) {
        final Long kept = this.seedKept.get(what);
        return kept == null || madeBy(details, what) > 0 ? 0 : kept;
    }

    private boolean eatsKeptSeed(final ICraftingPatternDetails details) {
        if (this.seedKept.isEmpty()) {
            return false;
        }
        for (final GenericStack in : details.getPatternInputs().getCondensed()) {
            if (in != null && this.keptFrom(details, in.what()) > 0) {
                return true;
            }
        }
        return false;
    }

    private boolean canCraft(final ICraftingPatternDetails details, final GenericStack[] condensedInputs) {
        if (!details.isCraftable()) {
            // Processing patterns are relatively easy
            for (final GenericStack input : condensedInputs) {
                if (input == null) {
                    continue;
                }
                final long needed = input.amount() + this.keptFrom(details, input.what());
                final long extracted = this.inventory.extract(input.what(), needed, Actionable.SIMULATE, this.machineSrc);

                if (extracted < needed) {
                    return false;
                }
            }
        } else if (details.canSubstitute() || details.canSubstituteFluids()) {
            // When substitutions are allowed, we have to keep track of which items we've reserved
            final GenericStack[] inputs = details.getInputs();
            final IPatternInputs patternInputs = details.getPatternInputs();
            final Map<AEKey, Long> consumedCount = this.consumedCount;
            consumedCount.clear();
            for (int i = 0; i < inputs.length; i++) {
                final List<GenericStack> substitutes = patternInputs.get(i).getOptions();
                if (substitutes.isEmpty()) {
                    continue;
                }

                boolean found = false;
                for (final GenericStack substitute : substitutes) {
                    // A substitute's amount is per one of the encoded ingredient, so a bucket slot filled by
                    // the network asks for a bucket's worth and not for one millibucket.
                    final long needed = substitute.amount() * inputs[i].amount();

                    for (final var entry : this.inventory.getItemList().findFuzzy(substitute.what(), FuzzyMode.IGNORE_ALL)) {
                        final AEKey fuzzKey = entry.getKey();
                        final long alreadyConsumed = consumedCount.getOrDefault(fuzzKey, 0L);
                        final long withKept = needed + this.keptFrom(details, fuzzKey);
                        if (entry.getLongValue() - alreadyConsumed < withKept) {
                            continue; // Already fully consumed by a previous slot of this recipe
                        }

                        final long extracted = this.inventory.extract(fuzzKey, withKept, Actionable.SIMULATE, this.machineSrc);

                        if (extracted >= withKept) {
                            consumedCount.merge(fuzzKey, needed, Long::sum);
                            found = true;
                            break;
                        }
                    }
                    if (found) {
                        break;
                    }
                }

                if (!found) {
                    return false;
                }
            }

        } else {
            // When no substitutions can occur, we can simply check that all items are accounted since
            // each type of item should only occur once
            for (final GenericStack g : condensedInputs) {
                if (g == null) {
                    continue;
                }
                // Mostly the CPU holds the input under the pattern's own key: one look-up answers, where walking every
                // variant of the item (each charge of an electric tool is one) took an eighth of a big craft's time.
                final long needed = g.amount() + this.keptFrom(details, g.what());
                if (this.inventory.extract(g.what(), needed, Actionable.SIMULATE, this.machineSrc) >= needed) {
                    continue;
                }
                boolean found = false;
                long remaining = needed;

                for (final var entry : this.inventory.getItemList().findFuzzy(g.what(), FuzzyMode.IGNORE_ALL)) {
                    final long extracted = this.inventory.extract(entry.getKey(), remaining, Actionable.SIMULATE, this.machineSrc);

                    if (extracted >= remaining) {
                        found = true;
                        break;
                    } else if (extracted > 0) {
                        remaining -= extracted;
                    }
                }

                if (!found) {
                    return false;
                }
            }

        }

        return true;
    }

    public void cancel() {
        // A screen can hold a CPU that let go of its blocks. Its job and items are the core's now, and handing them
        // out from here as well would double them.
        if (this.isDetached) {
            return;
        }

        // A completed job is swept through here too (see the VirtualPatternDetails branch in
        // updateCraftingLogic), and completeJob() has already reported it. Only a job still running is a
        // cancellation.
        final boolean wasRunning = !this.isComplete;

        if (this.myLastLink != null) {
            this.myLastLink.cancel();
        }

        // Notify GUI listeners about everything this CPU currently holds (stored, waiting-for, pending) before
        // we clear it all out, so the container can refresh every row instead of just going stale.
        final KeyCounter changed = new KeyCounter();
        this.getListOfItem(changed, CraftingItemList.ALL);
        for (final AEKey key : changed.keySet()) {
            this.postChange(key, this.machineSrc);
        }

        this.isComplete = true;
        this.myLastLink = null;
        this.clearTasks();
        this.pushBackoff.clear();
        this.visitedMediums.clear();
        this.drafts.clear();

        final List<AEKey> keys = new ArrayList<>(this.waitingFor.keySet());
        this.waitingFor.clear(); // see completeJob(): reset() keeps the keys and isBusy() counts keys
        this.promised.clear();

        if (wasRunning) {
            postJobFinished(true);
        }
        notifyRequester(true);
        this.requestingPlayerUUID = null;
        this.requestingPlayerName = null;
        this.setCraftPriority(0);
        this.finalOutput = null;
        this.updateCPU();

        for (final AEKey key : keys) {
            this.postCraftingStatusChange(key);
        }

        this.storeItems(); // marks dirty
    }

    public void updateCraftingLogic(final IGrid grid, final IEnergyGrid eg, final CraftingGridCache cc) {
        if (this.isDestroyed || !this.getCore().isActive()) {
            return;
        }

        if (this.myLastLink != null) {
            if (this.myLastLink.isCanceled()) {
                this.myLastLink = null;
                this.cancel();
            }
        }

        if (this.isComplete) {
            if (this.inventory.getItemList().isEmpty()) {
                return;
            }

            // A full network refuses the leftovers every tick; asking once a second is enough.
            if (this.storeRetry > 0) {
                this.storeRetry--;
                return;
            }

            this.storeItems();
            if (!this.inventory.getItemList().isEmpty()) {
                this.storeRetry = 20;
            }
            return;
        }

        if (!this.tasks.isEmpty() || !this.waitingFor.isEmpty()) {
            this.updateElapsedTime();
        }

        this.waiting = false;
        if (this.waiting || this.tasks.isEmpty()) // nothing to do here...
        {
            return;
        }

        this.remainingOperations = this.accelerator + 1 - (this.usedOps[0] + this.usedOps[1] + this.usedOps[2]);
        final int started = this.remainingOperations;

        // executeCrafting runs again for as long as anything moved, so within one tick the same task can be
        // asked several times. A task that has already answered "not enough ingredients", and a medium that
        // has already answered "busy", will answer the same on every re-pass - both are remembered for the
        // tick and forgotten at the end of it, so nothing stays skipped for longer than that. What a busy
        // medium will take anyway is not remembered with it: that depends on the pattern being offered.
        this.workableTasks.clear();
        for (final Entry<ICraftingPatternDetails, TaskProgress> task : this.tasks.entrySet()) {
            this.workableTasks.add(task);
        }
        this.busyMediums.clear();
        this.busyRefusals.clear();
        this.pushBackoff.keySet().retainAll(this.tasks.keySet());
        this.drafts.keySet().retainAll(this.tasks.keySet());
        this.keepSeeds();

        if (this.remainingOperations > 0) {
            do {
                this.somethingChanged = false;
                this.executeCrafting(eg, cc);
            } while (this.somethingChanged && this.remainingOperations > 0);
        }

        this.workableTasks.clear();
        this.busyMediums.clear();
        this.busyRefusals.clear();

        this.usedOps[2] = this.usedOps[1];
        this.usedOps[1] = this.usedOps[0];
        this.usedOps[0] = started - this.remainingOperations;

        if (this.remainingOperations > 0 && !this.somethingChanged) {
            this.waiting = true;
        }
    }

    private void executeCrafting(final IEnergyGrid eg, final CraftingGridCache cc) {
        if (this.suspended) {
            return;
        }

        final Iterator<Entry<ICraftingPatternDetails, TaskProgress>> i = this.workableTasks.iterator();

        while (i.hasNext()) {
            final Entry<ICraftingPatternDetails, TaskProgress> e = i.next();

            if (e.getValue().value <= 0) {
                this.tasks.remove(e.getKey());
                i.remove();
                continue;
            }

            final ICraftingPatternDetails details = e.getKey();

            if (this.canCraft(details, details.getPatternInputs().getCondensed())) {
                if (details instanceof VirtualPatternDetails) {
                    // Not a registered pattern, so no medium will ever claim to provide for it -
                    // its ingredients are already gathered at this point, so that's the craft done.
                    this.completeJob();
                    this.cancel();
                    return;
                }

                InventoryCrafting ic = null;
                Draft draft = null;
                GenericStack[] extras = EMPTY_EXTRAS;
                GenericStack[] fabricated = EMPTY_EXTRAS;

                Queue<ICraftingMedium> mediums = visitedMediums.get(details);
                if (mediums == null || mediums.isEmpty()) {
                    final List<ICraftingMedium> known = cc.getMediums(details);
                    if (mediums == null) {
                        mediums = new ArrayDeque<>(known.size());
                        visitedMediums.put(details, mediums);
                    }
                    for (final ICraftingMedium medium : known) {
                        if (medium != null) {
                            mediums.add(medium);
                        }
                    }
                }

                while (!mediums.isEmpty()) {

                    ICraftingMedium m = mediums.poll();

                    if (e.getValue().value <= 0 || m == null) {
                        continue;
                    }

                    // Busy is worked out once a tick and remembered; whether this particular pattern
                    // gets through anyway is asked every time, because it depends on the pattern.
                    if (this.busyMediums.contains(m) || m.isBusy()) {
                        this.busyMediums.add(m);

                        if (!m.acceptsWhileBusy(details)) {
                            continue;
                        }
                    }

                    if (this.backedOff(details, m)) {
                        continue;
                    }

                    final Set<ICraftingMedium> refusedBusy = this.busyRefusals.get(details);
                    if (refusedBusy != null && refusedBusy.contains(m)) {
                        continue;
                    }

                    if (m.isFakeCrafting() && !this.finishesJob(details)) {
                        continue;
                    }

                    final int copies = this.batchSize(details, m, e.getValue().value);
                    if (copies < 1) {
                        continue;
                    }

                    if (copies > 1) {
                        // A table laid out for one copy on an earlier medium is no use to a batch. A draft
                        // was never drawn, so it only has to be let go; it stays cached and is checked
                        // against the inventory before it is offered again.
                        if (draft != null) {
                            draft = null;
                            ic = null;
                        } else if (ic != null) {
                            this.putBack(details, ic, Arrays.asList(extras), Arrays.asList(fabricated));
                            ic = null;
                            extras = EMPTY_EXTRAS;
                            fabricated = EMPTY_EXTRAS;
                        }

                        final int pushed = this.pushBatch(eg, details, m, copies);
                        if (pushed < 0) {
                            break;
                        }
                        if (pushed == 0) {
                            continue;
                        }

                        e.getValue().value -= pushed;
                        if (e.getValue().value <= 0) {
                            continue;
                        }
                        if (this.remainingOperations == 0) {
                            return;
                        }
                        continue;
                    }

                    if (ic == null && isDraftable(details)) {
                        draft = this.draft(details);
                        if (draft == null) {
                            break;
                        }
                        ic = draft.table;
                    }

                    if (draft != null) {
                        final double sum = patternPower(details);
                        if (eg.extractAEPower(sum, Actionable.SIMULATE, PowerMultiplier.CONFIG) < sum - 0.01) {
                            continue;
                        }
                    }

                    if (ic == null) {
                        final GenericStack[] input = details.getInputs();
                        final double sum = patternPower(details);

                        // power... paid once the push goes through, like a draft's
                        if (eg.extractAEPower(sum, Actionable.SIMULATE, PowerMultiplier.CONFIG) < sum - 0.01) {
                            continue;
                        }
                        ic = new InventoryCrafting(new ContainerNull(), details.getTableWidth(), details.getTableHeight());

                        boolean found = false;
                        // Ingredients an InventoryCrafting cannot hold - a fluid, or an addon's own key
                        // type. Kept beside the table and handed to the medium with it; the two halves
                        // are all-or-nothing, and the put-back below restores both.
                        final List<GenericStack> extraInputs = new ArrayList<>();
                        // Keys drawn to assemble a container that the crafting grid then carries as an
                        // item. They travel with the table rather than beside it, so neither the table
                        // nor extraInputs can give them back - hence a list of their own.
                        final List<GenericStack> fabricatedInputs = new ArrayList<>();

                        for (int x = 0; x < input.length; x++) {
                            if (input[x] != null) {
                                found = false;
                                final IPatternInput slot = details.getPatternInputs().get(x);

                                if (details.isCraftable() && slot.isFabricated()
                                        && input[x].what() instanceof AEItemKey containerKey) {
                                    final GenericStack supplied = slot.getSupplied();
                                    final long needed = supplied.amount() * input[x].amount();

                                    // Simulate first: a partial draw would have to be undone by hand,
                                    // because what goes into the table is the container, not the key.
                                    if (this.inventory.extract(supplied.what(), needed, Actionable.SIMULATE, this.machineSrc) == needed) {
                                        this.inventory.extract(supplied.what(), needed, Actionable.MODULATE, this.machineSrc);
                                        this.postChange(supplied.what(), this.machineSrc);
                                        fabricatedInputs.add(new GenericStack(supplied.what(), needed));
                                        ic.setInventorySlotContents(x, containerKey.toStack((int) input[x].amount()));
                                        found = true;
                                    }
                                } else if (details.isCraftable() && input[x].what() instanceof AEItemKey) {
                                    final List<GenericStack> itemList;

                                    if (details.canSubstitute()) {
                                        final List<GenericStack> substitutes = slot.getOptions();
                                        itemList = new ArrayList<>();

                                        for (final GenericStack sub : substitutes) {
                                            for (final var entry : this.inventory.getItemList().findFuzzy(sub.what(), FuzzyMode.IGNORE_ALL)) {
                                                itemList.add(new GenericStack(entry.getKey(), entry.getLongValue()));
                                            }
                                        }
                                    } else {
                                        itemList = new ArrayList<>(1);

                                        final AEKey exactKey = input[x].what();
                                        if (this.inventory.getItemList().get(exactKey) > 0) {
                                            itemList.add(new GenericStack(exactKey, input[x].amount()));
                                        } else if (exactKey instanceof AEItemKey itemKey
                                                && (itemKey.getItem().isDamageable() || Platform.isGTDamageableItem(itemKey.getItem()))) {
                                            for (final var entry : this.inventory.getItemList().findFuzzy(exactKey, FuzzyMode.IGNORE_ALL)) {
                                                itemList.add(new GenericStack(entry.getKey(), entry.getLongValue()));
                                            }
                                        }
                                    }

                                    for (final GenericStack fuzz : itemList) {
                                        if (!(fuzz.what() instanceof AEItemKey fuzzItemKey)) {
                                            continue;
                                        }
                                        final int shown = (int) Math.min(input[x].amount(), fuzzItemKey.getMaxStackSize());

                                        if (PatternHelper.isValidKeyForSlot(details, x, fuzzItemKey, shown, this.getWorld())) {
                                            final long extracted = this.inventory.extract(fuzzItemKey, input[x].amount(), Actionable.MODULATE, this.machineSrc);

                                            if (extracted > 0) {
                                                this.postChange(fuzzItemKey, this.machineSrc);
                                                ic.setInventorySlotContents(x, fuzzItemKey.toStack((int) extracted));
                                                found = true;
                                                break;
                                            }
                                        }
                                    }
                                } else if (input[x].what() instanceof AEItemKey itemKey) {
                                    final long extracted = this.inventory.extract(itemKey, input[x].amount(), Actionable.MODULATE, this.machineSrc);

                                    if (extracted > 0) {
                                        this.postChange(itemKey, this.machineSrc);
                                        ic.setInventorySlotContents(x, itemKey.toStack((int) extracted));
                                        if (extracted == input[x].amount()) {
                                            found = true;
                                            continue;
                                        }
                                    }
                                } else {
                                    final AEKey what = input[x].what();
                                    final long extracted = this.inventory.extract(what, input[x].amount(), Actionable.MODULATE, this.machineSrc);

                                    if (extracted > 0) {
                                        this.postChange(what, this.machineSrc);
                                        extraInputs.add(new GenericStack(what, extracted));
                                        if (extracted == input[x].amount()) {
                                            found = true;
                                            continue;
                                        }
                                    }
                                }
                                // An ingredient that is not an item cannot travel in an InventoryCrafting,
                                // so this pattern cannot be pushed until the interface can carry one
                                // (stage 3 of the fluids decomposition). Leaving `found` false breaks out
                                // below, and nothing was taken from the network.
                                //
                                // The test used to sit *after* the extraction: a fluid ingredient was
                                // pulled out of storage with MODULATE, then rejected for not being an
                                // AEItemKey, and never reached `ic` - which is the only thing the
                                // put-back loop below restores from. The fluid was simply destroyed, and
                                // only the first one, because the loop breaks on the first failure.

                                if (!found) {
                                    break;
                                }
                            }
                        }

                        if (!found) {
                            this.putBack(details, ic, extraInputs, fabricatedInputs);
                            ic = null;
                            break;
                        }

                        extras = extraInputs.toArray(new GenericStack[0]);
                        fabricated = fabricatedInputs.toArray(new GenericStack[0]);
                    }

                    final boolean pushed = m.pushPattern(details, ic, extras);
                    this.recordPush(details, m, pushed);

                    if (pushed && draft == null) {
                        eg.extractAEPower(patternPower(details), Actionable.MODULATE, PowerMultiplier.CONFIG);
                    }

                    if (draft != null) {
                        if (pushed) {
                            this.drafts.remove(details);
                            this.drawDraft(eg, details, draft);
                            draft = null;
                        } else if (!draft.intact()) {
                            // The medium took some of the table and still said no. What left the table is
                            // in the machine now, so the inventory pays for it, as a drawn table would have.
                            this.drafts.remove(details);
                            this.drawTaken(draft);
                            draft = null;
                            ic = null;
                        }
                    }

                    if (pushed) {
                        this.toolsSent(ic);
                        this.somethingChanged = true;
                        this.remainingOperations--;

                        // Whatever this push is owed. Only collected for a medium that keeps it: everything
                        // in here is booked as arrived below, without any of it being made.
                        final List<GenericStack> owed = m.isFakeCrafting() ? new ArrayList<>() : null;

                        for (final GenericStack out : details.getCondensedOutputs()) {
                            if (out == null) {
                                continue;
                            }
                            this.postChange(out.what(), this.machineSrc);
                            this.waitingFor.add(out.what(), out.amount());
                            this.postCraftingStatusChange(out.what());
                            if (owed != null) {
                                owed.add(out);
                            }
                        }

                        if (details.isCraftable()) {
                            final NonNullList<ItemStack> left =
                                    Platform.getRemainingItems(details, ic, this.getWorld(), true);

                            for (int x = 0; x < left.size(); x++) {
                                final ItemStack output = left.get(x);
                                if (!output.isEmpty()) {
                                    final AEItemKey key = AEItemKey.of(output);
                                    if (key != null) {
                                        this.postChange(key, this.machineSrc);
                                        this.waitingFor.add(key, output.getCount());
                                        this.postCraftingStatusChange(key);
                                        if (owed != null) {
                                            owed.add(new GenericStack(key, output.getCount()));
                                        }
                                    }
                                }
                            }
                        }

                        ic = null; // hand off complete!
                        this.markDirty();

                        if (owed != null) {
                            for (final GenericStack out : owed) {
                                this.settle(out.what(), out.amount(), this.machineSrc, false);
                            }

                            // The job is over. Leaving the loop running would draw ingredients for a
                            // pattern nobody is waiting for any more, and nothing would give them back -
                            // and whatever else it had scheduled belongs to that job too. A real craft
                            // reaches completeJob() with every task already run down to zero, so nothing
                            // clears them there; this one gets there while its own task still stands, and
                            // isBusy() counts a standing task as work.
                            if (this.isComplete) {
                                this.clearTasks();
                                this.workableTasks.clear();
                                this.updateCPU();
                                return;
                            }
                        }

                        e.getValue().value--;
                        if (e.getValue().value <= 0) {
                            continue;
                        }

                        if (this.remainingOperations == 0) {
                            return;
                        }

                        // The seed was kept back for one copy; the next medium has to leave it too.
                        if (this.eatsKeptSeed(details) && !this.canCraft(details, details.getPatternInputs().getCondensed())) {
                            break;
                        }
                    }
                }

                if (ic != null && draft == null) {
                    this.putBack(details, ic, Arrays.asList(extras), Arrays.asList(fabricated));
                }
            } else {
                // Nothing that happens later in this tick can make the missing ingredients appear, so stop
                // asking until the next one. Still in this.tasks - only this tick's working copy loses it.
                i.remove();
            }
        }
    }

    /**
     * How many copies of a pattern go to this medium in one push: what it will take, capped by the
     * operations left this tick and by what the task still needs. A medium that settles jobs itself only
     * ever gets one, since it is handed the last craft of a job and nothing after it.
     */
    private int batchSize(final ICraftingPatternDetails details, final ICraftingMedium medium, final long remaining) {
        if (medium.isFakeCrafting() || details instanceof VirtualPatternDetails || this.eatsKeptSeed(details)) {
            return 1;
        }
        final int offered = medium.maxCopies(details);
        if (offered <= 1) {
            return offered;
        }
        return (int) Math.max(1, Math.min(Math.min(offered, this.remainingOperations), remaining));
    }

    /** One power per operation, as storage takes it: a bucket of fluid or 1000 mana is one, not a thousand. */
    private static double patternPower(final ICraftingPatternDetails details) {
        double sum = 0;
        for (final GenericStack input : details.getInputs()) {
            if (input != null) {
                sum += (double) input.amount() / Math.max(1, input.what().getAmountPerOperation());
            }
        }
        return sum;
    }

    /**
     * Pushes up to {@code wanted} copies of a pattern in one call. One copy is one operation, as it is for a
     * single push; what is saved is doing the drawing, the power and the bookkeeping once instead of
     * {@code wanted} times.
     *
     * @return how many copies went, 0 if the medium or the power refused them, or -1 if the CPU does not
     *         hold the ingredients for even one.
     */
    private int pushBatch(final IEnergyGrid eg, final ICraftingPatternDetails details, final ICraftingMedium medium,
            final int wanted) {
        final BatchPlan plan = BatchPlan.of(details, this.inventory.getItemList(), wanted, this.getWorld());
        if (plan == null) {
            return -1;
        }

        final double powerPerCopy = patternPower(details);

        int copies = plan.getCopies();
        if (powerPerCopy > 0) {
            final double affordable = eg.extractAEPower(powerPerCopy * copies, Actionable.SIMULATE, PowerMultiplier.CONFIG);
            copies = (int) Math.min(copies, Math.floor((affordable + 0.01) / powerPerCopy));
            if (copies < 1) {
                return 0;
            }
        }

        if (!plan.draw(this.inventory, copies, this.machineSrc)) {
            return -1;
        }
        for (final AEKey drawn : plan.getDrawnKeys()) {
            this.postChange(drawn, this.machineSrc);
        }

        final InventoryCrafting table = plan.getTable();
        final boolean pushed = medium.pushPattern(details, table, plan.getExtras(), copies);
        this.recordPush(details, medium, pushed);

        if (!pushed) {
            plan.putBack(this.inventory, copies, this.machineSrc);
            return 0;
        }

        eg.extractAEPower(powerPerCopy * copies, Actionable.MODULATE, PowerMultiplier.CONFIG);
        this.somethingChanged = true;
        this.remainingOperations -= copies;
        this.toolsSent(table);

        for (final GenericStack out : details.getCondensedOutputs()) {
            if (out != null) {
                this.expect(out.what(), out.amount() * copies);
            }
        }

        if (details.isCraftable()) {
            for (final ItemStack left : Platform.getRemainingItems(details, table, this.getWorld(), true)) {
                final AEItemKey key = left.isEmpty() ? null : AEItemKey.of(left);
                if (key != null) {
                    this.expect(key, (long) left.getCount() * copies);
                }
            }
        }

        this.markDirty();
        return copies;
    }

    private void expect(final AEKey what, final long amount) {
        this.postChange(what, this.machineSrc);
        this.waitingFor.add(what, amount);
        this.postCraftingStatusChange(what);
    }

    /**
     * How long a medium that keeps refusing a pattern is left alone, in ticks. A second is long enough to be
     * worth having and short enough that a destination which frees up is not noticeably delayed.
     */
    private static final long MAX_PUSH_BACKOFF = 20;

    /**
     * Whether this medium is currently being left alone for this pattern.
     * <p>
     * {@link ICraftingMedium#isBusy()} only means "has something queued to send". An interface pointed at a
     * chest that is full is not busy, so it takes a whole {@code pushPattern} - building an adaptor and
     * simulating the insert of every stack on the table - to find out it will refuse, and it did that every
     * tick, for every pattern. A refusal now doubles the wait before asking again, and one success clears
     * it, so a destination that starts accepting is missed at most once.
     */
    private boolean backedOff(final ICraftingPatternDetails details, final ICraftingMedium medium) {
        final Map<ICraftingMedium, long[]> mediums = this.pushBackoff.get(details);
        if (mediums == null) {
            return false;
        }

        final long[] entry = mediums.get(medium);
        return entry != null && this.getWorld().getTotalWorldTime() < entry[1];
    }

    private void recordPush(final ICraftingPatternDetails details, final ICraftingMedium medium, final boolean pushed) {
        if (pushed) {
            final Map<ICraftingMedium, long[]> mediums = this.pushBackoff.get(details);
            if (mediums != null) {
                mediums.remove(medium);
                if (mediums.isEmpty()) {
                    this.pushBackoff.remove(details);
                }
            }
            return;
        }
        if (medium.refusedAsBusy()) {
            this.busyRefusals.computeIfAbsent(details, d -> new HashSet<>()).add(medium);
            return;
        }

        final long[] entry = this.pushBackoff.computeIfAbsent(details, d -> new HashMap<>())
                .computeIfAbsent(medium, m -> new long[2]);
        entry[0] = entry[0] <= 0 ? 1 : Math.min(entry[0] * 2, MAX_PUSH_BACKOFF);
        entry[1] = this.getWorld().getTotalWorldTime() + entry[0];
    }

    /**
     * Returns a prepared crafting table to the CPU's inventory after no medium would take it.
     * <p>
     * All three parts have to come back together, because all three were taken out together: the items on
     * the table, the ingredients carried beside it that an {@link InventoryCrafting} cannot express, and the
     * keys that were drawn to assemble a container. That last group is the reason the table itself cannot be
     * read back slot by slot - a fabricated container is not something the network ever held, and putting it
     * into storage would be conjuring an item out of a fluid.
     */
    private void putBack(final ICraftingPatternDetails details, final InventoryCrafting ic,
            final Iterable<GenericStack> beside, final Iterable<GenericStack> assembled) {
        final IPatternInputs inputs = details.getPatternInputs();

        for (int x = 0; x < ic.getSizeInventory(); x++) {
            if (inputs.get(x).isFabricated()) {
                continue;
            }

            final ItemStack is = ic.getStackInSlot(x);
            if (!is.isEmpty()) {
                final AEItemKey key = AEItemKey.of(is);
                if (key != null) {
                    this.inventory.insert(key, is.getCount(), Actionable.MODULATE, this.machineSrc);
                }
            }
        }

        for (final GenericStack g : beside) {
            this.inventory.insert(g.what(), g.amount(), Actionable.MODULATE, this.machineSrc);
        }

        for (final GenericStack g : assembled) {
            this.inventory.insert(g.what(), g.amount(), Actionable.MODULATE, this.machineSrc);
        }
    }

    /**
     * Whether a pattern's table can be laid out before it is drawn: only items, and no container assembled from
     * other keys. Those two take something out of the inventory to build the table itself, so they keep being
     * drawn first and put back.
     */
    private static boolean isDraftable(final ICraftingPatternDetails details) {
        final GenericStack[] input = details.getInputs();
        final IPatternInputs slots = details.getPatternInputs();
        for (int x = 0; x < input.length; x++) {
            if (input[x] == null) {
                continue;
            }
            if (!(input[x].what() instanceof AEItemKey)) {
                return false;
            }
            if (details.isCraftable() && slots.get(x).isFabricated()) {
                return false;
            }
        }
        return true;
    }

    /** The cached table for a pattern while the inventory still holds all it shows, else a new one, or null. */
    @Nullable
    private Draft draft(final ICraftingPatternDetails details) {
        final Draft cached = this.drafts.get(details);
        if (cached != null && cached.intact() && cached.coveredBy(this.inventory.getItemList())) {
            return cached;
        }
        final Draft made = this.layOut(details);
        if (made == null) {
            this.drafts.remove(details);
        } else {
            this.drafts.put(details, made);
        }
        return made;
    }

    /**
     * Picks the ingredients as the drawing loop in {@link #executeCrafting} does, against what the inventory
     * holds less what earlier slots of this table already claimed, and makes the stacks; takes nothing.
     */
    @Nullable
    private Draft layOut(final ICraftingPatternDetails details) {
        final GenericStack[] input = details.getInputs();
        final KeyCounter held = this.inventory.getItemList();
        final Draft d = new Draft(new InventoryCrafting(new ContainerNull(), details.getTableWidth(), details.getTableHeight()), input.length);

        for (int x = 0; x < input.length; x++) {
            if (input[x] == null) {
                continue;
            }
            final AEItemKey key = (AEItemKey) input[x].what();
            final long amount = input[x].amount();

            if (!details.isCraftable()) {
                if (held.get(key) - d.claimed(key, x) < amount) {
                    return null;
                }
                d.put(x, key, (int) amount);
                continue;
            }

            final List<AEItemKey> options = new ArrayList<>(1);
            if (details.canSubstitute()) {
                for (final GenericStack sub : details.getPatternInputs().get(x).getOptions()) {
                    for (final var entry : held.findFuzzy(sub.what(), FuzzyMode.IGNORE_ALL)) {
                        if (entry.getKey() instanceof AEItemKey k) {
                            options.add(k);
                        }
                    }
                }
            } else if (held.get(key) > 0) {
                options.add(key);
            } else if (key.getItem().isDamageable() || Platform.isGTDamageableItem(key.getItem())) {
                for (final var entry : held.findFuzzy(key, FuzzyMode.IGNORE_ALL)) {
                    if (entry.getKey() instanceof AEItemKey k) {
                        options.add(k);
                    }
                }
            }

            boolean found = false;
            for (final AEItemKey option : options) {
                final int shown = (int) Math.min(amount, option.getMaxStackSize());
                if (!PatternHelper.isValidKeyForSlot(details, x, option, shown, this.getWorld())) {
                    continue;
                }
                final long free = Math.min(amount, held.get(option) - d.claimed(option, x));
                if (free > 0) {
                    d.put(x, option, (int) free);
                    found = true;
                    break;
                }
            }
            if (!found) {
                return null;
            }
        }
        return d;
    }

    /** Draws a taken draft from the inventory: its power, then every stack it was laid out with. */
    private void drawDraft(final IEnergyGrid eg, final ICraftingPatternDetails details, final Draft draft) {
        final double sum = patternPower(details);
        eg.extractAEPower(sum, Actionable.MODULATE, PowerMultiplier.CONFIG);
        for (int x = 0; x < draft.keys.length; x++) {
            if (draft.keys[x] != null) {
                this.drawFromInventory(draft.keys[x], draft.counts[x]);
            }
        }
    }

    /** Draws only what a refusing medium took off the table anyway. */
    private void drawTaken(final Draft draft) {
        for (int x = 0; x < draft.keys.length; x++) {
            if (draft.keys[x] == null) {
                continue;
            }
            final ItemStack now = draft.table.getStackInSlot(x);
            final int left = now == draft.stacks[x] ? Math.min(now.getCount(), draft.counts[x]) : 0;
            if (left < draft.counts[x]) {
                this.drawFromInventory(draft.keys[x], draft.counts[x] - left);
            }
        }
    }

    private void drawFromInventory(final AEItemKey key, final long amount) {
        final long drawn = this.inventory.extract(key, amount, Actionable.MODULATE, this.machineSrc);
        this.postChange(key, this.machineSrc);
        if (drawn < amount) {
            AELog.warn("Crafting CPU drew %d of %d %s for a pushed table", drawn, amount, key);
        }
    }

    /** A table laid out for a pattern, with the key and count each slot was made from. */
    private static final class Draft {
        final InventoryCrafting table;
        final AEItemKey[] keys;
        final int[] counts;
        /** The stacks as made, to see a medium that refused the table but took from it anyway. */
        final ItemStack[] stacks;

        Draft(final InventoryCrafting table, final int size) {
            this.table = table;
            this.keys = new AEItemKey[size];
            this.counts = new int[size];
            this.stacks = new ItemStack[size];
        }

        void put(final int slot, final AEItemKey key, final int count) {
            final ItemStack stack = key.toStack(count);
            this.keys[slot] = key;
            this.counts[slot] = count;
            this.stacks[slot] = stack;
            this.table.setInventorySlotContents(slot, stack);
        }

        /** How much of a key the slots before {@code slot} already hold. */
        long claimed(final AEItemKey key, final int slot) {
            long sum = 0;
            for (int x = 0; x < slot; x++) {
                if (key.equals(this.keys[x])) {
                    sum += this.counts[x];
                }
            }
            return sum;
        }

        /** Every slot still holds the very stack it was laid out with, at its count. */
        boolean intact() {
            for (int x = 0; x < this.keys.length; x++) {
                if (this.keys[x] != null) {
                    final ItemStack now = this.table.getStackInSlot(x);
                    if (now != this.stacks[x] || now.getCount() != this.counts[x]) {
                        return false;
                    }
                }
            }
            return true;
        }

        boolean coveredBy(final KeyCounter held) {
            for (int x = 0; x < this.keys.length; x++) {
                final AEItemKey key = this.keys[x];
                if (key == null || this.claimed(key, x) > 0) {
                    continue;
                }
                long need = 0;
                for (int y = x; y < this.keys.length; y++) {
                    if (key.equals(this.keys[y])) {
                        need += this.counts[y];
                    }
                }
                if (held.get(key) < need) {
                    return false;
                }
            }
            return true;
        }
    }

    private void storeItems() {
        Preconditions.checkState(isComplete, "CPU should be complete to prevent re-insertion when dumping items");
        final IGrid g = this.getGrid();

        if (g == null) {
            return;
        }

        final IStorageService sg = g.getCache(IStorageService.class);
        final MEStorage networkStorage = sg.getInventory();

        final KeyCounter held = this.inventory.getItemList();
        for (final AEKey what : new ArrayList<>(held.keySet())) {
            final long amount = held.get(what);
            if (amount <= 0) {
                continue;
            }

            this.postChange(what, this.machineSrc);

            final long extracted = this.inventory.extract(what, amount, Actionable.MODULATE, this.machineSrc);
            final long inserted = networkStorage.insert(what, extracted, Actionable.MODULATE, this.machineSrc);

            // The network was unable to receive all of the items, i.e. no or not enough storage space left
            if (inserted < extracted) {
                this.inventory.insert(what, extracted - inserted, Actionable.MODULATE, this.machineSrc);
            }
        }

        if (this.inventory.getItemList().isEmpty()) {
            this.inventory = new MECraftingInventory();
        }

        this.markDirty();
    }

    public ICraftingSubmitResult submitJob(final IGrid g, final ICraftingJob job, final IActionSource src, final ICraftingRequester requestingMachine, final int priority) {
        if (!this.tasks.isEmpty() || !this.waitingFor.isEmpty() || this.isBusy()) {
            return CraftingSubmitResult.failed(CraftingSubmitErrorCode.CPU_BUSY);
        }

        if (!(job instanceof CraftingJob)) {
            return CraftingSubmitResult.failed(CraftingSubmitErrorCode.INCOMPLETE_PLAN);
        }

        if (this.isDestroyed || !this.isActive()) {
            return CraftingSubmitResult.failed(CraftingSubmitErrorCode.CPU_OFFLINE);
        }

        if (this.availableStorage < job.getByteTotal()) {
            return CraftingSubmitResult.failed(CraftingSubmitErrorCode.CPU_TOO_SMALL);
        }

        final IStorageService sg = g.getCache(IStorageService.class);
        final MEStorage networkStorage = sg.getInventory();
        final MECraftingInventory ci = new MECraftingInventory(networkStorage, true, false, false);

        // setJob puts the job's stock into the cpu key by key before anything leaves the network: into a fresh
        // inventory, so a job that does not start takes none of it with it.
        final MECraftingInventory before = this.inventory;
        this.inventory = new MECraftingInventory();

        try {
            this.waitingFor.clear(); // see completeJob()
            this.promised.clear();
            ((CraftingJob) job).setJob(ci, this, src);
            if (ci.commit(src)) {
                for (final var entry : before.getItemList()) {
                    this.inventory.insert(entry.getKey(), entry.getLongValue(), Actionable.MODULATE, null);
                }
                this.finalOutput = job.getOutput();
                this.requestedAmount = this.finalOutput == null ? 0 : this.finalOutput.amount();
                this.waiting = false;
                this.isComplete = false;
                this.suspended = false;
                this.setCraftPriority(priority);

                // Store the requesting player if present.
                if (src instanceof PlayerSource playerSource && playerSource.player().isPresent()) {
                    final EntityPlayer player = playerSource.player().get();
                    this.requestingPlayerUUID = player.getUniqueID();
                    this.requestingPlayerName = player.getName();
                } else {
                    this.requestingPlayerUUID = null;
                    this.requestingPlayerName = null;
                }

                this.markDirty();

                this.updateCPU();
                final String craftID = this.generateCraftingID();

                this.myLastLink = new CraftingLink(this.generateLinkData(craftID, requestingMachine == null, false), this);

                this.prepareElapsedTime();

                if (requestingMachine == null) {
                    return CraftingSubmitResult.successful(this.myLastLink);
                }

                final ICraftingLink whatLink = new CraftingLink(this.generateLinkData(craftID, false, true), requestingMachine);

                this.submitLink(this.myLastLink);
                this.submitLink(whatLink);

                // Let listeners know about everything now sitting in/queued for this CPU, so the GUI can
                // populate its stored/active/pending rows as soon as the job starts (mirrors the old
                // post-submit postChange(ALL) loop).
                final KeyCounter changed = new KeyCounter();
                this.getListOfItem(changed, CraftingItemList.ALL);
                for (final AEKey key : changed.keySet()) {
                    this.postChange(key, this.machineSrc);
                }

                return CraftingSubmitResult.successful(whatLink);
            } else {
                this.abandonSubmit(before);
            }
        } catch (final CraftBranchFailure e) {
            this.abandonSubmit(before);
            // A branch that was there when the job was planned is gone now, so say what went missing.
            return CraftingSubmitResult.missingIngredient(e.getMissing());
        }

        return CraftingSubmitResult.missingIngredient(null);
    }

    /** Undoes what a job that did not start had already put into the cpu. */
    private void abandonSubmit(final MECraftingInventory before) {
        this.clearTasks();
        this.inventory = before;
        final List<AEKey> keys = new ArrayList<>(this.waitingFor.keySet());
        this.waitingFor.clear();
        this.promised.clear();
        for (final AEKey key : keys) {
            this.postCraftingStatusChange(key);
        }
    }

    @Override
    public boolean isBusy() {

        this.tasks.entrySet().removeIf(taskProgressEntry -> taskProgressEntry.getValue().value <= 0);

        if (!this.waitingFor.isEmpty() || !this.tasks.isEmpty()) {
            this.updateElapsedTime();
        }

        return !this.tasks.isEmpty() || !this.waitingFor.isEmpty();
    }

    @Override
    public boolean isSuspended() {
        return this.suspended;
    }

    public void setSuspended(final boolean suspended) {
        this.suspended = suspended;
    }

    @Override
    public int getCraftPriority() {
        return this.craftPriority;
    }

    /**
     * Higher goes first when two running jobs want the same machine, and equal priorities take turns; a job
     * that competes with nothing is not slowed down by a low one. The grid keeps the order the cpus are asked
     * in, so it is told the moment this moves.
     */
    public void setCraftPriority(final int priority) {
        if (this.craftPriority == priority) {
            return;
        }

        this.craftPriority = priority;
        this.markDirty();

        final IGrid g = this.getGrid();
        if (g != null) {
            final CraftingGridCache cc = g.getCache(ICraftingGrid.class);
            cc.markCraftOrderDirty();
        }
    }

    @Override
    public IActionSource getActionSource() {
        return this.machineSrc;
    }

    @Override
    public long getAvailableStorage() {
        return this.availableStorage;
    }

    @Override
    public int getCoProcessors() {
        return this.accelerator;
    }

    @Override
    public String getName() {
        return this.myName;
    }

    public boolean isActive() {
        final TileCraftingTile core = this.getCore();

        if (core == null) {
            return false;
        }

        final IGridNode node = core.getActionableNode();
        if (node == null) {
            return false;
        }

        return node.isActive();
    }

    private String generateCraftingID() {
        final long now = System.currentTimeMillis();
        final int hash = System.identityHashCode(this);
        final int hmm = this.finalOutput == null ? 0 : this.finalOutput.hashCode();

        return Long.toString(now, Character.MAX_RADIX) + '-' + Integer.toString(hash, Character.MAX_RADIX) + '-' + Integer.toString(hmm, Character.MAX_RADIX);
    }

    private NBTTagCompound generateLinkData(final String craftingID, final boolean standalone, final boolean req) {
        final NBTTagCompound tag = new NBTTagCompound();

        tag.setString("CraftID", craftingID);
        tag.setBoolean("canceled", false);
        tag.setBoolean("done", false);
        tag.setBoolean("standalone", standalone);
        tag.setBoolean("req", req);

        return tag;
    }

    private void submitLink(final ICraftingLink myLastLink2) {
        if (this.getGrid() != null) {
            final CraftingGridCache cc = this.getGrid().getCache(ICraftingGrid.class);
            cc.addLink((CraftingLink) myLastLink2);
        }
    }

    public void getListOfItem(final KeyCounter list, final CraftingItemList whichList) {
        switch (whichList) {
            case ACTIVE:
                for (final var entry : this.waitingFor) {
                    list.add(entry.getKey(), entry.getLongValue());
                }
                break;
            case PENDING:
                for (final Entry<ICraftingPatternDetails, TaskProgress> t : this.tasks.entrySet()) {
                    for (final GenericStack out : t.getKey().getCondensedOutputs()) {
                        if (out == null) {
                            continue;
                        }
                        list.add(out.what(), out.amount() * t.getValue().value);
                    }
                }
                break;
            case STORAGE:
                this.inventory.getAvailableStacks(list);
                break;
            default:
            case ALL:
                this.inventory.getAvailableStacks(list);

                for (final var entry : this.waitingFor) {
                    list.add(entry.getKey(), entry.getLongValue());
                }

                for (final Entry<ICraftingPatternDetails, TaskProgress> t : this.tasks.entrySet()) {
                    for (final GenericStack out : t.getKey().getCondensedOutputs()) {
                        if (out == null) {
                            continue;
                        }
                        list.add(out.what(), out.amount() * t.getValue().value);
                    }
                }
                break;
        }
    }

    public void addStorage(final AEKey what, final long amount) {
        this.inventory.insert(what, amount, Actionable.MODULATE, null);
    }

    public void addEmitable(final AEKey what, final long amount) {
        this.waitingFor.add(what, amount);
        this.promised.add(what, amount);
        this.postCraftingStatusChange(what);
    }

    /** How much of what the cpu waits for is merely promised - see {@link #promised}. */
    public long getPromised(final AEKey what) {
        return this.promised.get(what);
    }

    /**
     * Forgets the job's steps, and with them the tools it was holding for those steps.
     */
    private void clearTasks() {
        this.tasks.clear();
        this.tools.clear();
        this.toolsOut.clear();
    }

    public void addCrafting(final ICraftingPatternDetails details, final long crafts) {
        TaskProgress i = this.tasks.get(details);

        if (i == null) {
            this.tasks.put(details, i = new TaskProgress());
            this.rememberTools(details);
        }

        i.value += crafts;
    }

    /**
     * Notes which of a pattern's ingredients are spent a little at a time rather than used up - tools.
     * <p>
     * Worked out from the patterns the job was given rather than told by the plan, because it is the same
     * answer either way and the cpu is the only thing that needs it.
     */
    private void rememberTools(final ICraftingPatternDetails details) {
        final GenericStack[] inputs = details.getInputs();
        final IPatternInputs slots = details.getPatternInputs();

        for (int x = 0; x < inputs.length; x++) {
            if (inputs[x] != null && slots.get(x).getUses() > IPatternInput.CONSUMED) {
                for (final GenericStack option : slots.get(x).getOptions()) {
                    this.tools.add(option.what());
                }
            }
        }
    }

    /**
     * Whether this is a worn version of a tool the job is holding, come back from the machine that used it.
     * <p>
     * A tool leaves the cpu whole and returns a little more worn, which is a different key - so nothing is
     * waiting for it, and without this it would drift off into network storage while the job that owns it
     * kept asking for another. It is claimed back instead, and is spent for as long as it lasts.
     *
     * @return the tool it is a worn version of, while one of those is still out, or null
     */
    @Nullable
    private AEKey returningTool(final AEKey what) {
        if (this.toolsOut.isEmpty() || !(what instanceof AEItemKey worn)) {
            return null;
        }
        final AEKey tool = this.toolOf(worn.getItem());
        return tool != null && this.toolsOut.get(tool) > 0 ? tool : null;
    }

    @Nullable
    private AEKey toolOf(final Item item) {
        for (final AEKey tool : this.tools) {
            if (tool instanceof AEItemKey whole && whole.getItem() == item) {
                return tool;
            }
        }
        return null;
    }

    /** Counts the tools a pushed table took to the machine. */
    private void toolsSent(@Nullable final InventoryCrafting table) {
        if (this.tools.isEmpty() || table == null) {
            return;
        }
        for (int x = 0; x < table.getSizeInventory(); x++) {
            final ItemStack is = table.getStackInSlot(x);
            final AEKey tool = is.isEmpty() ? null : this.toolOf(is.getItem());
            if (tool != null) {
                this.toolsOut.add(tool, is.getCount());
            }
        }
    }

    public GenericStack getItemStack(final AEKey what, final CraftingItemList storage2) {
        long amount;

        switch (storage2) {
            case STORAGE:
                amount = this.inventory.getItemList().get(what);
                break;
            case ACTIVE:
                amount = this.waitingFor.get(what);
                break;
            case PENDING:
                amount = 0;
                for (final Entry<ICraftingPatternDetails, TaskProgress> t : this.tasks.entrySet()) {
                    for (final GenericStack out : t.getKey().getCondensedOutputs()) {
                        if (out != null && out.what().equals(what)) {
                            amount += out.amount() * t.getValue().value;
                        }
                    }
                }
                break;
            default:
            case ALL:
                throw new IllegalStateException("Invalid Operation");
        }

        return new GenericStack(what, amount);
    }

    public void writeToNBT(final NBTTagCompound data) {
        final NBTTagCompound finalOutputTag = new NBTTagCompound();
        GenericStack.writeTag(finalOutputTag, this.finalOutput);
        data.setTag("finalOutput", finalOutputTag);

        data.setTag("inventory", this.writeKeyCounter(this.inventory.getItemList()));
        data.setBoolean("waiting", this.waiting);
        data.setBoolean("isComplete", this.isComplete);
        data.setBoolean("suspended", this.suspended);
        data.setInteger("craftPriority", this.craftPriority);

        if (this.myLastLink != null) {
            final NBTTagCompound link = new NBTTagCompound();
            this.myLastLink.writeToNBT(link);
            data.setTag("link", link);
        }

        final NBTTagList list = new NBTTagList();
        for (final Entry<ICraftingPatternDetails, TaskProgress> e : this.tasks.entrySet()) {
            final NBTTagCompound item;
            if (e.getKey() instanceof VirtualPatternDetails virtual) {
                // No pattern item stands behind it, and it is the task that ends the job.
                item = new NBTTagCompound();
                item.setTag("virtualInputs", this.writeStacks(virtual.getInputs()));
                item.setTag("virtualOutputs", this.writeStacks(virtual.getOutputs()));
            } else {
                item = e.getKey().getPattern().writeToNBT(new NBTTagCompound());
            }
            item.setLong("craftingProgress", e.getValue().value);
            list.appendTag(item);
        }
        data.setTag("tasks", list);

        data.setTag("waitingFor", this.writeKeyCounter(this.waitingFor));
        data.setTag("promised", this.writeKeyCounter(this.promised));
        data.setTag("toolsOut", this.writeKeyCounter(this.toolsOut));

        data.setLong("elapsedTime", this.getElapsedTime());
        data.setLong("requestedAmount", this.requestedAmount);
        data.setLong("startItemCount", this.getStartItemCount());
        data.setLong("remainingItemCount", this.getRemainingItemCount());

        if (Platform.isServer() && this.requestingPlayerUUID != null) {
            data.setUniqueId("requestingPlayerUUID", this.requestingPlayerUUID);
        }
        if (this.requestingPlayerName != null) {
            data.setString("requestingPlayerName", this.requestingPlayerName);
        }
    }

    private NBTTagList writeKeyCounter(final KeyCounter counter) {
        final NBTTagList out = new NBTTagList();

        for (final var entry : counter) {
            final NBTTagCompound tag = new NBTTagCompound();
            GenericStack.writeTag(tag, new GenericStack(entry.getKey(), entry.getLongValue()));
            out.appendTag(tag);
        }

        return out;
    }

    private NBTTagList writeStacks(final GenericStack[] stacks) {
        final NBTTagList out = new NBTTagList();

        for (final GenericStack stack : stacks) {
            final NBTTagCompound tag = new NBTTagCompound();
            GenericStack.writeTag(tag, stack);
            out.appendTag(tag);
        }

        return out;
    }

    private GenericStack[] readStacks(final NBTTagList tag) {
        final List<GenericStack> out = new ArrayList<>();

        for (int x = 0; x < tag.tagCount(); x++) {
            final GenericStack stack = GenericStack.readTag(tag.getCompoundTagAt(x));
            if (stack != null) {
                out.add(stack);
            }
        }

        return out.toArray(new GenericStack[0]);
    }

    private KeyCounter readKeyCounter(final NBTTagList tag) {
        final KeyCounter out = new KeyCounter();

        if (tag == null) {
            return out;
        }

        for (int x = 0; x < tag.tagCount(); x++) {
            final GenericStack stack = GenericStack.readTag(tag.getCompoundTagAt(x));
            if (stack != null) {
                out.add(stack.what(), stack.amount());
            }
        }

        return out;
    }

    void done() {
        final TileCraftingTile core = this.getCore();

        core.setCoreBlock(true);

        if (core.getPreviousState() != null) {
            this.readFromNBT(core.getPreviousState());
            core.setPreviousState(null);
        }

        this.updateCPU();
        this.updateName();
        this.updateSelectionMode();
    }

    public void readFromNBT(final NBTTagCompound data) {
        this.finalOutput = data.hasKey("finalOutput") ? GenericStack.readTag(data.getCompoundTag("finalOutput")) : null;

        for (final var entry : this.readKeyCounter((NBTTagList) data.getTag("inventory"))) {
            this.inventory.insert(entry.getKey(), entry.getLongValue(), Actionable.MODULATE, this.machineSrc);
        }

        this.waiting = data.getBoolean("waiting");
        this.isComplete = data.getBoolean("isComplete");
        this.suspended = data.getBoolean("suspended");
        this.craftPriority = data.getInteger("craftPriority");

        if (data.hasKey("link")) {
            final NBTTagCompound link = data.getCompoundTag("link");
            this.myLastLink = new CraftingLink(link, this);
            this.submitLink(this.myLastLink);
        }

        final NBTTagList list = data.getTagList("tasks", 10);
        for (int x = 0; x < list.tagCount(); x++) {
            final NBTTagCompound item = list.getCompoundTagAt(x);
            if (item.hasKey("virtualOutputs")) {
                final TaskProgress tp = new TaskProgress();
                tp.value = item.getLong("craftingProgress");
                this.tasks.put(new VirtualPatternDetails(this.readStacks(item.getTagList("virtualInputs", 10)),
                        this.readStacks(item.getTagList("virtualOutputs", 10))), tp);
                continue;
            }
            final ItemStack pattern = new ItemStack(item);
            if (!pattern.isEmpty() && pattern.getItem() instanceof ICraftingPatternItem) {
                final ICraftingPatternItem cpi = (ICraftingPatternItem) pattern.getItem();
                final ICraftingPatternDetails details = cpi.getPatternForItem(pattern, this.getWorld());
                if (details != null) {
                    final TaskProgress tp = new TaskProgress();
                    tp.value = item.getLong("craftingProgress");
                    this.tasks.put(details, tp);
                    this.rememberTools(details);
                }
            }
        }

        this.waitingFor = this.readKeyCounter((NBTTagList) data.getTag("waitingFor"));
        this.promised = this.readKeyCounter((NBTTagList) data.getTag("promised"));
        this.toolsOut = this.readKeyCounter((NBTTagList) data.getTag("toolsOut"));
        for (final var entry : this.waitingFor) {
            this.postCraftingStatusChange(entry.getKey());
        }

        this.lastTime = System.nanoTime();
        this.elapsedTime = data.getLong("elapsedTime");
        this.requestedAmount = data.getLong("requestedAmount");
        this.startItemCount = data.getLong("startItemCount");
        this.remainingItemCount = data.getLong("remainingItemCount");

        if (Platform.isServer() && data.hasUniqueId("requestingPlayerUUID")) {
            this.requestingPlayerUUID = data.getUniqueId("requestingPlayerUUID");
        }
        this.requestingPlayerName = data.hasKey("requestingPlayerName")
                ? data.getString("requestingPlayerName")
                : null;
    }

    @Override
    public CpuSelectionMode getSelectionMode() {
        return this.selectionMode;
    }

    /**
     * Sets the mode and records it in every block of the CPU, so that it survives the cluster being formed again.
     */
    public void setSelectionMode(final CpuSelectionMode mode) {
        this.selectionMode = mode;
        for (final TileCraftingTile te : this.tiles) {
            te.setSelectionMode(mode);
        }
    }

    /**
     * Takes the mode from the blocks the CPU was formed from. Blocks that have never been told a mode do not
     * count, so extending a CPU with fresh blocks keeps its mode; blocks that disagree - two CPUs with different
     * modes merged into one - leave it {@link CpuSelectionMode#ANY}. Nothing is written back, so taking the
     * merged CPU apart again gives each half the mode its own blocks still remember.
     */
    private void updateSelectionMode() {
        CpuSelectionMode found = null;
        for (final TileCraftingTile te : this.tiles) {
            final CpuSelectionMode mode = te.getSelectionMode();
            if (mode == null) {
                continue;
            }
            if (found != null && found != mode) {
                found = CpuSelectionMode.ANY;
                break;
            }
            found = mode;
        }

        this.selectionMode = found == null ? CpuSelectionMode.ANY : found;
    }

    public void updateName() {
        this.myName = "";
        for (final TileCraftingTile te : this.tiles) {

            if (te.hasCustomInventoryName()) {
                if (this.myName.length() > 0) {
                    this.myName += ' ' + te.getCustomInventoryName();
                } else {
                    this.myName = te.getCustomInventoryName();
                }
            }
        }
    }

    private World getWorld() {
        return this.getCore().getWorld();
    }

    /**
     * @return how much of {@code what} this job is currently waiting to receive back.
     */
    public long making(final AEKey what) {
        return this.waitingFor.get(what);
    }

    public void breakCluster() {
        final TileCraftingTile t = this.getCore();

        if (t != null) {
            t.breakCluster();
        }
    }

    private void prepareElapsedTime() {
        this.lastTime = System.nanoTime();
        this.elapsedTime = 0;

        final KeyCounter list = new KeyCounter();

        this.getListOfItem(list, CraftingItemList.ACTIVE);
        this.getListOfItem(list, CraftingItemList.PENDING);

        long itemCount = 0;
        for (final var entry : list) {
            itemCount += entry.getLongValue();
        }

        this.startItemCount = itemCount;
        this.remainingItemCount = itemCount;
    }

    private void updateElapsedTime() {
        final long nextStartTime = System.nanoTime();
        this.elapsedTime = this.getElapsedTime() + nextStartTime - this.lastTime;
        this.lastTime = nextStartTime;
    }

    @Override
    public long getElapsedTime() {
        return this.elapsedTime;
    }

    @Override
    public String getSourcePlayer() {
        if (this.requestingPlayerName != null) {
            return this.requestingPlayerName;
        }

        if (Platform.isServer() && this.requestingPlayerUUID != null) {
            final EntityPlayer player = AppEng.proxy.getPlayerByUUID(this.requestingPlayerUUID);
            return player == null ? null : player.getName();
        }

        return null;
    }

    @Override
    public long getRemainingItemCount() {
        return this.remainingItemCount;
    }

    @Override
    public long getStartItemCount() {
        return this.startItemCount;
    }

    private static class TaskProgress {
        private long value;
    }
}
