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

package appeng.me.cache;


import appeng.api.config.CraftingMode;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridStorage;
import appeng.api.networking.crafting.*;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.events.MENetworkCraftingCpuChange;
import appeng.api.networking.events.MENetworkCraftingPatternChange;
import appeng.api.networking.events.MENetworkEventSubscribe;
import appeng.api.networking.events.MENetworkPostCacheConstruction;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.AEKeyFilter;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.IStorageSink;
import appeng.api.storage.MEStorage;
import appeng.crafting.CraftingJob;
import appeng.crafting.CraftingLink;
import appeng.crafting.CraftingSubmitResult;
import appeng.crafting.CraftingLinkNexus;
import appeng.crafting.CraftingWatcher;
import appeng.me.helpers.InterestManager;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.tile.crafting.TileCraftingStorageTile;
import appeng.tile.crafting.TileCraftingTile;
import com.google.common.collect.*;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.*;
import java.util.Map.Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.stream.StreamSupport;


/**
 * Replaces the old {@code IMEInventoryHandler<IAEItemStack>}/{@code ICellProvider} dual role of this
 * class: craftable-but-not-stored keys are no longer smuggled into the storage system as a fake cell.
 * They are exposed directly through {@link #getCraftables(AEKeyFilter)} (contract change §8.3), and
 * changes are pushed to interested {@link ICraftingWatcherHost}s the same way AE2-original's
 * {@code CraftingService} does it, instead of round-tripping through the storage grid.
 * <p>
 * The old "fake storage cell at max priority" trick used to detect job completion (a crafting CPU
 * used to register itself as an {@code IMEInventoryHandler} so it would see the network trying to
 * insert the item it was waiting for) still exists, just expressed through the current API: this
 * cache mounts itself as a normal-priority-{@code MAX_VALUE} {@link MEStorage} via
 * {@link IStorageProvider}/{@link IStorageMounts}, and forwards inserts to whichever
 * {@link CraftingCPUCluster} is waiting for that key.
 */
public class CraftingGridCache implements ICraftingGrid, ICraftingProviderHelper, IStorageProvider, MEStorage,
        IStorageSink {

    private static final ExecutorService CRAFTING_POOL;
    /**
     * Highest priority first. Only a priority: two patterns of equal priority are equally good, and this
     * must never be used anywhere that would take that for "the same pattern" - which is what a sorted set
     * does, and what used to throw one of them away. See {@link #recalculateCraftingPatterns()}.
     */
    private static final Comparator<ICraftingPatternDetails> COMPARATOR = Comparator.comparingInt(ICraftingPatternDetails::getPriority).reversed();

    static {
        final ThreadFactory factory = ar -> {
            final Thread thread = new Thread(ar, "AE Crafting Calculator");
            thread.setDaemon(true);
            return thread;
        };

        // A few at once and the rest in line: a player asking for one heavy craft after another used to get a
        // thread for each, all counting to the end beside the server.
        final int threads = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);
        CRAFTING_POOL = Executors.newFixedThreadPool(threads, factory);
    }

    private final Set<CraftingCPUCluster> craftingCPUClusters = new HashSet<>();
    /** The same clusters, in the order they are offered work. See {@link #orderedCPUs()}. */
    private List<CraftingCPUCluster> orderedCPUClusters = new ArrayList<>();
    private boolean craftOrderDirty = true;
    // Insertion-ordered, both of them: the order patterns are offered in decides which of two equally
    // preferred ones a job reaches for, and a hash order would have that answer change between sessions.
    private final Set<ICraftingProvider> craftingProviders = new LinkedHashSet<>();
    private final Map<IGridNode, ICraftingWatcher> craftingWatchers = new HashMap<>();
    private final IGrid grid;
    /*
     * The pattern index. Crafting calculations read it from the calculator threads while the tick rebuilds it, so
     * a rebuild fills new collections and swaps them in whole: a reader sees the old index or the new one, never
     * an emptied one halfway through being filled again.
     */
    private volatile Object2ObjectMap<ICraftingPatternDetails, List<ICraftingMedium>> craftingMethods = new Object2ObjectLinkedOpenHashMap<>();
    private volatile Object2ObjectMap<AEKey, ImmutableList<ICraftingPatternDetails>> craftableItems = new Object2ObjectOpenHashMap<>();
    private static final int MAX_MEDIUMS_BY_INSTANCE = 4096;
    private volatile MediumsByInstance mediumsByInstance;
    /** Where providers add their patterns while a rebuild runs; null outside one. */
    private Object2ObjectMap<ICraftingPatternDetails, List<ICraftingMedium>> buildingMethods;
    private Set<AEKey> buildingEmitable;
    /**
     * Keys every one of whose patterns sits in a medium that settles jobs itself. Recomputed with the
     * pattern list and handed out by identity, so a terminal can diff it the way it diffs the craftables.
     */
    private Set<AEKey> fakeCraftableItems = Collections.emptySet();
    private volatile Set<AEKey> emitableItems = new HashSet<>();
    /** Nulled wherever the two collections above are mutated. See {@link #getCraftables()}. */
    private Set<AEKey> craftablesCache;
    private final Map<String, CraftingLinkNexus> craftingLinks = new HashMap<>();
    private final Multimap<AEKey, CraftingWatcher> interests = HashMultimap.create();
    private final InterestManager<CraftingWatcher> interestManager = new InterestManager<>(this.interests);
    private IEnergyGrid energyGrid;
    int i;
    private boolean updateList = false;
    private boolean updatePatterns = false;

    public CraftingGridCache(final IGrid grid) {
        this.grid = grid;
    }

    @MENetworkEventSubscribe
    public void afterCacheConstruction(final MENetworkPostCacheConstruction cacheConstruction) {
        this.energyGrid = this.grid.getCache(IEnergyGrid.class);

        final IStorageService storageService = this.grid.getCache(IStorageService.class);
        storageService.addGlobalStorageProvider(this);
    }

    /**
     * Mounts this cache itself at the highest possible priority, so completed crafting jobs are
     * observed before any regular cell gets a chance to swallow the item silently.
     */
    @Override
    public void mountInventories(final IStorageMounts storageMounts) {
        storageMounts.mount(this, Integer.MAX_VALUE);
    }

    /**
     * Gives every waiting {@link CraftingCPUCluster} a chance to claim (part of) an insertion before
     * it lands in regular storage. See the class javadoc for why this exists.
     * <p>
     * What a cpu claims does not stay here - it is held by the job and then handed to whoever ordered it -
     * which is why this cache is an {@link IStorageSink}: were the network to count the claim as stored,
     * every crafted item would be counted twice, once here and once where it really ends up.
     */
    @Override
    public long insert(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
        long remaining = amount;

        for (final CraftingCPUCluster cpu : this.orderedCPUs()) {
            if (remaining <= 0) {
                break;
            }
            remaining -= cpu.injectItems(what, remaining, mode, source);
        }

        return amount - remaining;
    }

    @Override
    public void onUpdateTick() {
        if (this.updateList) {
            this.updateList = false;
            this.updateCPUClusters();
        }

        if (updatePatterns) {
            this.recalculateCraftingPatterns();
            this.updatePatterns = false;
        }

        final Iterator<CraftingLinkNexus> craftingLinkIterator = this.craftingLinks.values().iterator();
        while (craftingLinkIterator.hasNext()) {
            if (craftingLinkIterator.next().isDead(this.grid, this)) {
                craftingLinkIterator.remove();
            }
        }

        final List<CraftingCPUCluster> cpus = this.orderedCPUs();
        this.rotateEqualPriorities(cpus);

        for (final CraftingCPUCluster cpu : cpus) {
            cpu.updateCraftingLogic(this.grid, this.energyGrid, this);
        }
    }

    /**
     * The clusters in priority order. Both the tick and {@link #insert} walk this, so the job that is offered a
     * freed machine first is also offered a returning item first.
     * <p>
     * Rebuilding replaces the list rather than sorting it in place: a job finishing inside the tick loop below
     * resets its priority, and the insert that follows would otherwise re-sort the list being iterated.
     */
    private List<CraftingCPUCluster> orderedCPUs() {
        if (this.craftOrderDirty) {
            this.craftOrderDirty = false;

            final List<CraftingCPUCluster> ordered = new ArrayList<>(this.craftingCPUClusters);
            ordered.sort(Comparator.comparingInt(CraftingCPUCluster::getCraftPriority).reversed());
            this.orderedCPUClusters = ordered;
        }

        return this.orderedCPUClusters;
    }

    /** Called when a cpu's priority moves, since the order above is only rebuilt when something says so. */
    public void markCraftOrderDirty() {
        this.craftOrderDirty = true;
    }

    /**
     * One step per tick within each run of equal priorities, so two jobs that are worth the same take turns at
     * a freed machine instead of the earlier one holding it forever.
     */
    private void rotateEqualPriorities(final List<CraftingCPUCluster> cpus) {
        int start = 0;

        for (int i = 1; i <= cpus.size(); i++) {
            if (i == cpus.size() || cpus.get(i).getCraftPriority() != cpus.get(start).getCraftPriority()) {
                if (i - start > 1) {
                    Collections.rotate(cpus.subList(start, i), -1);
                }
                start = i;
            }
        }
    }

    @Override
    public void removeNode(final IGridNode gridNode, final IGridHost machine) {
        if (machine instanceof ICraftingWatcherHost) {
            final ICraftingWatcher craftingWatcher = this.craftingWatchers.get(gridNode);
            if (craftingWatcher != null) {
                craftingWatcher.reset();
                this.craftingWatchers.remove(gridNode);
            }
        }

        if (machine instanceof ICraftingRequester) {
            for (final CraftingLinkNexus link : this.craftingLinks.values()) {
                if (link.isMachine(machine)) {
                    link.removeNode();
                }
            }
        }

        if (machine instanceof TileCraftingTile) {
            this.updateList = true;
        }

        if (machine instanceof ICraftingProvider) {
            this.craftingProviders.remove(machine);
            this.updatePatterns = true;
        }
    }

    @Override
    public void addNode(final IGridNode gridNode, final IGridHost machine) {
        if (machine instanceof ICraftingWatcherHost) {
            final ICraftingWatcherHost watcherHost = (ICraftingWatcherHost) machine;
            final CraftingWatcher watcher = new CraftingWatcher(this, watcherHost);
            this.craftingWatchers.put(gridNode, watcher);
            watcherHost.updateWatcher(watcher);
        }

        if (machine instanceof ICraftingRequester) {
            for (final ICraftingLink link : ((ICraftingRequester) machine).getRequestedJobs()) {
                if (link instanceof CraftingLink) {
                    this.addLink((CraftingLink) link);
                }
            }
        }

        if (machine instanceof TileCraftingTile) {
            this.updateList = true;
        }

        if (machine instanceof ICraftingProvider) {
            this.craftingProviders.add((ICraftingProvider) machine);
            this.updatePatterns = true;
        }
    }

    @Override
    public void onSplit(final IGridStorage destinationStorage) { // nothing!
    }

    @Override
    public void onJoin(final IGridStorage sourceStorage) {
        // nothing!
    }

    @Override
    public void populateGridStorage(final IGridStorage destinationStorage) {
        // nothing!
    }

    private void updatePatterns() {
        this.updatePatterns = true;
    }

    /**
     * What tells two patterns apart when the same thing can be made several ways: the pattern item itself,
     * so the same encoded pattern sitting in ten interfaces is one way of making it rather than ten. A
     * pattern with nothing encoded - a virtual one, or a test's - stands only for itself.
     */
    private static Object patternIdentity(final ICraftingPatternDetails details) {
        final ItemStack encoded = details.getPattern();
        final AEItemKey key = encoded == null ? null : AEItemKey.of(encoded);

        return key == null ? details : key;
    }

    private void recalculateCraftingPatterns() {
        final Object2ObjectMap<AEKey, ImmutableList<ICraftingPatternDetails>> oldItems = this.craftableItems;
        final Set<AEKey> oldEmitableItems = this.emitableItems;

        final Object2ObjectMap<ICraftingPatternDetails, List<ICraftingMedium>> methods = new Object2ObjectLinkedOpenHashMap<>();
        final Object2ObjectMap<AEKey, ImmutableList<ICraftingPatternDetails>> craftable = new Object2ObjectOpenHashMap<>();
        final Set<AEKey> emitable = new HashSet<>();

        // re-create list..
        this.buildingMethods = methods;
        this.buildingEmitable = emitable;
        try {
            for (final ICraftingProvider provider : this.craftingProviders) {
                provider.provideCrafting(this);
            }
        } finally {
            this.buildingMethods = null;
            this.buildingEmitable = null;
        }

        final Object2ObjectMap<AEKey, List<ICraftingPatternDetails>> tmpCraft = new Object2ObjectLinkedOpenHashMap<>();
        final Object2ObjectMap<AEKey, Set<Object>> alreadyOffered = new Object2ObjectLinkedOpenHashMap<>();

        // new craftables!
        for (final ICraftingPatternDetails details : methods.keySet()) {
            final Object identity = patternIdentity(details);

            for (final GenericStack out : details.getOutputs()) {
                if (out == null) {
                    continue;
                }
                final AEKey key = out.what();

                // Two copies of one pattern are one way of making the thing, and so are two output slots
                // holding the same key. Two *different* patterns are not, whatever their priorities.
                if (alreadyOffered.computeIfAbsent(key, k -> new HashSet<>()).add(identity)) {
                    tmpCraft.computeIfAbsent(key, k -> new ArrayList<>()).add(details);
                }
            }
        }

        // make them immutable
        for (final Entry<AEKey, List<ICraftingPatternDetails>> e : tmpCraft.entrySet()) {
            // A stable sort, so patterns of equal priority stay in the order they were offered in.
            e.getValue().sort(COMPARATOR);
            craftable.put(e.getKey(), ImmutableList.copyOf(e.getValue()));
        }

        this.craftingMethods = methods;
        this.craftableItems = craftable;
        this.emitableItems = emitable;

        this.craftablesCache = null;
        this.recalculateFakeCraftables();

        // Figure out which keys flipped craftable-state (either via a pattern or an emitter) so
        // interested ICraftingWatcherHosts can be told, mirroring AE2-original's CraftingService
        // instead of pushing the change through the storage grid (removed, see contract §8.3).
        final Set<AEKey> changed = new HashSet<>();

        for (final AEKey key : oldItems.keySet()) {
            if (!this.craftableItems.containsKey(key)) {
                changed.add(key);
            }
        }
        for (final AEKey key : this.craftableItems.keySet()) {
            if (!oldItems.containsKey(key)) {
                changed.add(key);
            }
        }
        for (final AEKey key : oldEmitableItems) {
            if (!this.emitableItems.contains(key)) {
                changed.add(key);
            }
        }
        for (final AEKey key : this.emitableItems) {
            if (!oldEmitableItems.contains(key)) {
                changed.add(key);
            }
        }

        for (final AEKey key : changed) {
            this.notifyCraftableChange(key);
        }
    }

    private void notifyCraftableChange(final AEKey what) {
        for (final CraftingWatcher watcher : this.interestManager.get(what)) {
            watcher.getHost().onRequestChange(this, what);
        }
    }

    private void updateCPUClusters() {
        this.craftingCPUClusters.clear();
        this.craftOrderDirty = true;

        for (Object cls: StreamSupport.stream(grid.getMachinesClasses().spliterator(), false).filter(TileCraftingStorageTile.class::isAssignableFrom).toArray()) {
            for (final IGridNode cst : this.grid.getMachines((Class<? extends IGridHost>) cls)) {
                final TileCraftingStorageTile tile = (TileCraftingStorageTile) cst.getMachine();
                final CraftingCPUCluster cluster = (CraftingCPUCluster) tile.getCluster();
                if (cluster != null) {
                    this.craftingCPUClusters.add(cluster);

                    if (cluster.getLastCraftingLink() != null) {
                        this.addLink((CraftingLink) cluster.getLastCraftingLink());
                    }
                }
            }
        }

    }

    public void addLink(final CraftingLink link) {
        if (link.isStandalone()) {
            return;
        }

        CraftingLinkNexus nexus = this.craftingLinks.get(link.getCraftingID());
        if (nexus == null) {
            this.craftingLinks.put(link.getCraftingID(), nexus = new CraftingLinkNexus(link.getCraftingID()));
        }

        link.setNexus(nexus);
    }

    @MENetworkEventSubscribe
    public void updateCPUClusters(final MENetworkCraftingCpuChange c) {
        this.updateList = true;
    }

    @MENetworkEventSubscribe
    public void updateCPUClusters(final MENetworkCraftingPatternChange c) {
        this.updatePatterns();
    }

    @Override
    public void addCraftingOption(final ICraftingMedium medium, final ICraftingPatternDetails api) {
        final Object2ObjectMap<ICraftingPatternDetails, List<ICraftingMedium>> methods =
                this.buildingMethods != null ? this.buildingMethods : this.craftingMethods;
        List<ICraftingMedium> details = methods.get(api);
        if (details == null) {
            details = new ArrayList<>();
            details.add(medium);
            methods.put(api, details);
        } else {
            details.add(medium);
        }
    }

    @Override
    public void setEmitable(final AEKey what) {
        (this.buildingEmitable != null ? this.buildingEmitable : this.emitableItems).add(what);
        this.craftablesCache = null;
    }

    @Override
    public ImmutableCollection<ICraftingPatternDetails> getCraftingFor(final AEKey whatToCraft, final ICraftingPatternDetails details, final int slotIndex, final World world) {
        final ImmutableList<ICraftingPatternDetails> res = this.craftableItems.get(whatToCraft);

        if (res == null) {
            return ImmutableSet.of();
        }

        // A non-null parent means this is an ingredient of something else. A pattern whose result never
        // comes back cannot be one: the step after it would wait for an item that is never made.
        return details == null ? res : this.withoutFakeCrafting(res);
    }

    /**
     * @return whether every medium holding this pattern settles the job itself, so nothing it makes ever
     *         reaches the network.
     */
    public boolean isFakeCrafting(final ICraftingPatternDetails details) {
        return isFakeCrafting(this.craftingMethods.get(details));
    }

    public static boolean isFakeCrafting(final List<ICraftingMedium> mediums) {
        if (mediums == null || mediums.isEmpty()) {
            return false;
        }

        for (final ICraftingMedium medium : mediums) {
            if (!medium.isFakeCrafting()) {
                return false;
            }
        }

        return true;
    }

    /**
     * The craftable keys that only a player can ask for, because every pattern making them is fake.
     * Immutable and replaced wholesale, so holding the reference is a valid "nothing changed" check.
     */
    public Set<AEKey> getFakeCraftables() {
        return this.fakeCraftableItems;
    }

    private ImmutableCollection<ICraftingPatternDetails> withoutFakeCrafting(final ImmutableList<ICraftingPatternDetails> res) {
        ImmutableList.Builder<ICraftingPatternDetails> kept = null;

        for (int i = 0; i < res.size(); i++) {
            final ICraftingPatternDetails details = res.get(i);
            if (this.isFakeCrafting(details)) {
                if (kept == null) {
                    kept = ImmutableList.builder();
                    kept.addAll(res.subList(0, i));
                }
            } else if (kept != null) {
                kept.add(details);
            }
        }

        return kept == null ? res : kept.build();
    }

    private void recalculateFakeCraftables() {
        final Set<AEKey> fake = new HashSet<>();

        for (final Entry<AEKey, ImmutableList<ICraftingPatternDetails>> e : this.craftableItems.entrySet()) {
            boolean allFake = true;
            for (final ICraftingPatternDetails details : e.getValue()) {
                if (!this.isFakeCrafting(details)) {
                    allFake = false;
                    break;
                }
            }
            if (allFake) {
                fake.add(e.getKey());
            }
        }

        this.fakeCraftableItems = fake.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(fake);
    }

    @Override
    public Future<ICraftingJob> beginCraftingJob(final World world, final IGrid grid, final IActionSource actionSrc, final GenericStack craftWhat, final CraftingMode mode, final ICraftingCallback cb) {
        if (world == null || grid == null || actionSrc == null || craftWhat == null) {
            throw new IllegalArgumentException("Invalid Crafting Job Request");
        }

        final CraftingJob job = new CraftingJob(world, grid, actionSrc, craftWhat, mode, cb);

        return CRAFTING_POOL.submit(job, job);
    }

    @Override
    public Future<ICraftingJob> beginCraftingJobFromDetails(final World world, final IGrid grid, final IActionSource actionSrc, final GenericStack craftWhat, final ICraftingPatternDetails rootPattern, final ICraftingCallback cb) {
        if (world == null || grid == null || actionSrc == null || craftWhat == null || rootPattern == null) {
            throw new IllegalArgumentException("Invalid Crafting Job Request");
        }

        final CraftingJob job = new CraftingJob(world, grid, actionSrc, craftWhat, rootPattern, cb);

        return CRAFTING_POOL.submit(job, job);
    }

    @Override
    public ICraftingSubmitResult submitJob(final ICraftingJob job, final ICraftingRequester requestingMachine, final ICraftingCPU target, final boolean prioritizePower, final IActionSource src, final int priority) {
        if (job.isSimulation()) {
            return CraftingSubmitResult.failed(CraftingSubmitErrorCode.INCOMPLETE_PLAN);
        }

        CraftingCPUCluster cpuCluster = null;

        if (target instanceof CraftingCPUCluster) {
            cpuCluster = (CraftingCPUCluster) target;

            // A reference kept from before the CPU formed anew, or one from another network: a job put there
            // would sit in a cluster nothing ticks or saves.
            if (cpuCluster.isDestroyed()) {
                return CraftingSubmitResult.failed(CraftingSubmitErrorCode.CPU_OFFLINE);
            }
            if (!this.hasCpu(cpuCluster)) {
                return CraftingSubmitResult.failed(CraftingSubmitErrorCode.NO_CPU_FOUND);
            }

            // A CPU kept for players or for automation is kept for them however it was asked for. The screens
            // leave such a CPU out of the table they offer, and this is what holds when the request comes from
            // somewhere else - an addon, or a client that sent a stale selection.
            if (!cpuCluster.getSelectionMode().accepts(src)) {
                return CraftingSubmitResult.noSuitableCpu(new UnsuitableCpus(0, 0, 0, 1));
            }
        }

        if (target == null) {
            if (this.craftingCPUClusters.isEmpty()) {
                return CraftingSubmitResult.failed(CraftingSubmitErrorCode.NO_CPU_FOUND);
            }

            final List<CraftingCPUCluster> validCpusClusters = new ArrayList<>();
            int offline = 0;
            int busy = 0;
            int tooSmall = 0;
            int excluded = 0;
            for (final CraftingCPUCluster cpu : this.craftingCPUClusters) {
                if (!cpu.isActive()) {
                    offline++;
                } else if (cpu.isBusy()) {
                    busy++;
                } else if (cpu.getAvailableStorage() < job.getByteTotal()) {
                    tooSmall++;
                } else if (!cpu.getSelectionMode().accepts(src)) {
                    excluded++;
                } else {
                    validCpusClusters.add(cpu);
                }
            }

            if (validCpusClusters.isEmpty()) {
                return CraftingSubmitResult.noSuitableCpu(new UnsuitableCpus(offline, busy, tooSmall, excluded));
            }

            Collections.sort(validCpusClusters, (firstCluster, nextCluster) -> {
                if (prioritizePower) {
                    final int comparison1 = Long.compare(nextCluster.getCoProcessors(), firstCluster.getCoProcessors());
                    if (comparison1 != 0) {
                        return comparison1;
                    }
                    return Long.compare(nextCluster.getAvailableStorage(), firstCluster.getAvailableStorage());
                }

                final int comparison2 = Long.compare(firstCluster.getCoProcessors(), nextCluster.getCoProcessors());
                if (comparison2 != 0) {
                    return comparison2;
                }
                return Long.compare(firstCluster.getAvailableStorage(), nextCluster.getAvailableStorage());
            });

            cpuCluster = validCpusClusters.get(0);
        }

        if (cpuCluster == null) {
            return CraftingSubmitResult.failed(CraftingSubmitErrorCode.NO_CPU_FOUND);
        }

        return cpuCluster.submitJob(this.grid, job, src, requestingMachine, priority);
    }

    @Override
    public ImmutableSet<ICraftingCPU> getCpus() {
        return ImmutableSet.copyOf(new ActiveCpuIterator(this.craftingCPUClusters));
    }

    @Override
    public boolean canEmitFor(final AEKey someItem) {
        return this.emitableItems.contains(someItem);
    }

    /**
     * Both collections are keyed by {@link AEKey}, so one key is a lookup. The interface's default answers
     * the same question by walking every pattern and building a set for it, which is what an interface with
     * nothing in stock ends up doing per slot per update.
     */
    @Override
    public boolean isCraftable(final AEKey what) {
        return this.craftableItems.containsKey(what) || this.emitableItems.contains(what);
    }

    /**
     * Held until the patterns change, so a terminal that asks every tick gets the same object back and can
     * skip its craftable diff entirely. Immutable because callers keep the reference to compare against.
     */
    @Override
    public Set<AEKey> getCraftables() {
        if (this.craftablesCache == null) {
            this.craftablesCache = ImmutableSet.<AEKey>builder()
                    .addAll(this.craftableItems.keySet())
                    .addAll(this.emitableItems)
                    .build();
        }
        return this.craftablesCache;
    }

    @Override
    public Set<AEKey> getCraftables(final AEKeyFilter filter) {
        final Set<AEKey> result = new HashSet<>();

        for (final AEKey key : this.craftableItems.keySet()) {
            if (filter.matches(key)) {
                result.add(key);
            }
        }
        for (final AEKey key : this.emitableItems) {
            if (filter.matches(key)) {
                result.add(key);
            }
        }

        return result;
    }

    @Override
    public boolean isRequesting(final AEKey what) {
        return this.requesting(what) > 0;
    }

    @Override
    public long requesting(final AEKey what) {
        if (what == null) {
            return 0;
        }
        long requested = 0;

        for (final CraftingCPUCluster cluster : this.craftingCPUClusters) {
            requested += cluster.making(what);
        }

        return requested;
    }

    @Override
    public Collection<ICraftingMedium> getMediums() {
        final Set<ICraftingMedium> all = new LinkedHashSet<>();
        for (final List<ICraftingMedium> mediums : this.craftingMethods.values()) {
            all.addAll(mediums);
        }
        return all;
    }

    @Override
    public List<ICraftingMedium> getMediums(final ICraftingPatternDetails key) {
        final Object2ObjectMap<ICraftingPatternDetails, List<ICraftingMedium>> methods = this.craftingMethods;
        MediumsByInstance memo = this.mediumsByInstance;
        if (memo == null || memo.methods != methods) {
            memo = new MediumsByInstance(methods);
            this.mediumsByInstance = memo;
        }

        synchronized (memo) {
            List<ICraftingMedium> mediums = memo.found.get(key);
            if (mediums != null) {
                return mediums;
            }
            mediums = methods.get(key);
            if (mediums == null) {
                return ImmutableList.of();
            }
            if (memo.found.size() < MAX_MEDIUMS_BY_INSTANCE) {
                memo.found.put(key, mediums);
            }
            return mediums;
        }
    }

    /**
     * The lists a pattern index gave, by the very pattern object asked for. A running job keeps the pattern it
     * was planned with, and once the index is rebuilt that is no longer the object in it: finding it there again
     * compares the whole pattern item, which for a big crafting table is a deep walk of its tag every tick.
     * Only lists found are kept: they are the index's own, so a medium added later shows up in them.
     */
    private static final class MediumsByInstance {
        final Object2ObjectMap<ICraftingPatternDetails, List<ICraftingMedium>> methods;
        final Map<ICraftingPatternDetails, List<ICraftingMedium>> found = new IdentityHashMap<>();

        MediumsByInstance(final Object2ObjectMap<ICraftingPatternDetails, List<ICraftingMedium>> methods) {
            this.methods = methods;
        }
    }

    public boolean hasCpu(final ICraftingCPU cpu) {
        if (cpu instanceof CraftingCPUCluster) {
            return this.craftingCPUClusters.contains((CraftingCPUCluster) cpu);
        }
        return false;
    }

    public InterestManager<CraftingWatcher> getInterestManager() {
        return this.interestManager;
    }

    private static class ActiveCpuIterator implements Iterator<ICraftingCPU> {

        private final Iterator<CraftingCPUCluster> iterator;
        private CraftingCPUCluster cpuCluster;

        public ActiveCpuIterator(final Collection<CraftingCPUCluster> o) {
            this.iterator = o.iterator();
            this.cpuCluster = null;
        }

        @Override
        public boolean hasNext() {
            this.findNext();

            return this.cpuCluster != null;
        }

        private void findNext() {
            while (this.iterator.hasNext() && this.cpuCluster == null) {
                this.cpuCluster = this.iterator.next();
                if (!this.cpuCluster.isActive() || this.cpuCluster.isDestroyed()) {
                    this.cpuCluster = null;
                }
            }
        }

        @Override
        public ICraftingCPU next() {
            final ICraftingCPU o = this.cpuCluster;
            this.cpuCluster = null;

            return o;
        }

        @Override
        public void remove() {
            // no..
        }
    }
}
