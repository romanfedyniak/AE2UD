/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2013 - 2014, AlgorithmX2, All rights reserved.
 * Copyright (c) 2026 AE2UD contributors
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

package appeng.me.storage;


import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import javax.annotation.Nullable;

import com.github.bsideup.jabel.Desugar;
import com.google.common.base.Preconditions;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;

import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageChangeSource;
import appeng.api.storage.MEStorage;


/**
 * Manages all {@link MEStorage} mounted onto the network. Replaces {@code NetworkInventoryHandler}, which was
 * generic over a single storage channel; this one handles keys of any registered type at once, and this is the
 * single object every other cache/service on the network inserts into and extracts from.
 * <p/>
 * Consumed by {@code appeng.me.cache} (the storage service caches and mounts inventories through
 * {@link #mount(int, MEStorage)}/{@link #unmount(MEStorage)}); its public shape is frozen by the migration
 * contract and must not change without coordinating with that package.
 */
public class NetworkStorage implements MEStorage, IStorageChangeSource {
    private static final Comparator<Integer> PRIORITY_SORTER = (o1, o2) -> Integer.compare(o2, o1);

    // This flag prevents both concurrent modifications of the mounted storage while
    // they're being iterated, and recursive extract/insert/list operations.
    private boolean mountsInUse;

    private final NavigableMap<Integer, List<MEStorage>> priorityInventory;
    private final List<MEStorage> secondPassInventories = new ArrayList<>();

    private static final int MAX_LAST_TAKERS = 8192;
    /**
     * The mount each key went into last. Forgotten whenever a mount comes or goes, and for a key when it is taken
     * out of another mount of the same priority: that one has room again, and may stand before this one.
     */
    private final Map<AEKey, LastTaker> lastTaker = new HashMap<>();

    // Queued mount/unmount operations that occurred while an insert/extract was ongoing.
    // Only non-null if something is queued.
    @Nullable
    private List<QueuedOperation> queuedOperations;

    private final StorageChangeListeners listeners = new StorageChangeListeners();
    private final Listener forwarder = this::post;
    /** The thread passing a change on right now, if any. */
    @Nullable
    private Thread posting;

    /**
     * Whether any mount is sticky, and whether that is still known. Worth keeping because the sticky pass in
     * {@link #insert} walks every mount before the ordinary one does, and on a network with no Sticky Card at
     * all - which is most of them - that walk finds nothing and costs about half of what an insertion costs.
     */
    private boolean stickyMountsKnown = false;
    private boolean anyStickyMounts = false;
    private final Runnable stickyChanged = () -> this.stickyMountsKnown = false;

    /** The network this storage belongs to, whose Security Station says who may put in and take out. */
    @Nullable
    private final IGrid grid;
    @Nullable
    private ISecurityGrid security;

    public NetworkStorage() {
        this(null);
    }

    public NetworkStorage(@Nullable final IGrid grid) {
        this.priorityInventory = new TreeMap<>(PRIORITY_SORTER);
        this.grid = grid;
    }

    /**
     * Whether the Security Station refuses this source: a player by their own card, a machine of another network
     * by that network's owner when it takes out. A machine of this network is the network's own, and one of
     * another network may always put in: an assembler hands back what the network's own interface sent it.
     */
    private boolean denied(final IActionSource src, final SecurityPermissions permission) {
        if (this.grid == null) {
            return false;
        }
        if (this.security == null) {
            this.security = this.grid.getCache(ISecurityGrid.class);
        }
        if (this.security == null || !this.security.isAvailable()) {
            return false;
        }

        if (src.player().isPresent()) {
            return !this.security.hasPermission(src.player().get(), permission);
        }
        if (src.machine().isPresent()) {
            final IGridNode node = src.machine().get().getActionableNode();
            if (node == null || node.getGrid() == null) {
                return true;
            }
            if (node.getGrid() != this.grid && permission != SecurityPermissions.INJECT) {
                // A network with no station of its own acts as whoever placed the machine.
                final ISecurityGrid other = node.getGrid().getCache(ISecurityGrid.class);
                final int who = other != null && other.isAvailable() ? other.getOwner() : node.getPlayerID();
                return !this.security.hasPermission(who, permission);
            }
        }
        return false;
    }

    @Override
    public void addChangeListener(final Listener listener) {
        this.listeners.addChangeListener(listener);
    }

    @Override
    public void removeChangeListener(final Listener listener) {
        this.listeners.removeChangeListener(listener);
    }

    /**
     * Moves a stack and says so. A mount that reports for itself is left to do it - it knows about changes this
     * network never asked for, and counting the same insert here as well would double it. The same goes for a
     * mount that keeps nothing it takes ({@link appeng.api.storage.IStorageSink}): what it accepted is not
     * there to be counted.
     */
    private long insertInto(final MEStorage inv, final AEKey what, final long amount, final Actionable type,
            final IActionSource src) {
        final long inserted = inv.insert(what, amount, type, src);

        if (inserted > 0 && type == Actionable.MODULATE && !reportsForItself(inv)) {
            this.post(what, inserted);
        }

        return inserted;
    }

    /**
     * Inserts as {@link #insertInto} and remembers the mount, with its priority's list, if it took the key. Not one
     * that destroys what it is given: it never refuses, so asked first it would go on taking the key for good while
     * the mounts before it have room.
     */
    private long taken(final MEStorage inv, final List<MEStorage> level, final AEKey what, final long amount,
            final Actionable type, final IActionSource src) {
        final long inserted = this.insertInto(inv, what, amount, type, src);
        if (inserted > 0 && !this.anyStickyMounts && !voidsOverflow(inv)
                && inv.extract(what, 1, Actionable.SIMULATE, src) > 0) {
            if (this.lastTaker.size() >= MAX_LAST_TAKERS) {
                this.lastTaker.clear();
            }
            this.lastTaker.put(what, new LastTaker(inv, level));
        }
        return inserted;
    }

    private long extractFrom(final MEStorage inv, final List<MEStorage> level, final AEKey what, final long amount,
            final Actionable mode, final IActionSource src) {
        final long extracted = inv.extract(what, amount, mode, src);

        if (extracted > 0 && mode == Actionable.MODULATE) {
            final LastTaker hint = this.lastTaker.get(what);
            if (hint != null && hint.level() == level && hint.storage() != inv) {
                this.lastTaker.remove(what);
            }
            if (!reportsForItself(inv)) {
                this.post(what, -extracted);
            }
        }

        return extracted;
    }

    /**
     * Tells the listeners, unless this network is already telling them on this thread. A storage bus on an
     * interface of this same network, or two networks with a bus on each other's interface, hand every change
     * back here; it has been counted, and passing it on again would never end.
     */
    private void post(final AEKey what, final long delta) {
        final Thread current = Thread.currentThread();
        if (this.posting == current) {
            return;
        }

        final Thread outer = this.posting;
        this.posting = current;
        try {
            this.listeners.post(what, delta);
        } finally {
            this.posting = outer;
        }
    }

    public void mount(final int priority, final MEStorage inventory) {
        if (this.mountsInUse) {
            if (this.queuedOperations == null) {
                this.queuedOperations = new ArrayList<>();
            }
            this.queuedOperations.add(new MountOperation(priority, inventory));
        } else {
            this.priorityInventory.computeIfAbsent(priority, k -> new ArrayList<>()).add(inventory);
            this.lastTaker.clear();

            if (reportsForItself(inventory)) {
                ((IStorageChangeSource) inventory).addChangeListener(this.forwarder);
            }

            this.stickyMountsKnown = false;
            if (inventory instanceof MEInventoryHandler handler) {
                handler.setStickyObserver(this.stickyChanged);
            }
        }
    }

    public void unmount(final MEStorage inventory) {
        if (this.mountsInUse) {
            if (this.queuedOperations == null) {
                this.queuedOperations = new ArrayList<>();
            }
            this.queuedOperations.add(new UnmountOperation(inventory));
        } else {
            if (reportsForItself(inventory)) {
                ((IStorageChangeSource) inventory).removeChangeListener(this.forwarder);
            }

            this.stickyMountsKnown = false;
            this.lastTaker.clear();
            if (inventory instanceof MEInventoryHandler handler) {
                handler.setStickyObserver(null);
            }

            final var prioIt = this.priorityInventory.entrySet().iterator();
            while (prioIt.hasNext()) {
                final var prioEntry = prioIt.next();

                final var inventories = prioEntry.getValue();
                if (inventories.remove(inventory) && inventories.isEmpty()) {
                    prioIt.remove();
                }
            }
        }
    }

    @Override
    public long insert(final AEKey what, final long amount, final Actionable type, final IActionSource src) {
        if (this.mountsInUse) {
            return 0; // Prevent recursive use
        }
        if (this.denied(src, SecurityPermissions.INJECT)) {
            return 0;
        }

        long remaining = amount;

        this.mountsInUse = true;
        try {
            // Sticky Card pass (AE2UD-specific, no upstream equivalent - see CONTRACT.md §10, recovered from the
            // pre-migration NetworkInventoryHandler's stickyPriorityInventory). Sticky mounts get first crack at
            // any key they're "interested" in (same predicate as isPreferredStorageFor: whitelisted, or already
            // holding a matching stack), in priority order and across every priority level. Unlike an ordinary
            // preferred mount, if ANY sticky mount claims interest in `what`, insertion must not fall through to
            // non-sticky mounts afterwards - even if the sticky mount(s) can't hold all of `remaining`. The excess
            // is simply not inserted this call, exactly like the old sticky pass returning early.
            boolean stickyClaimed = false;
            if (this.hasStickyMounts()) {
                for (final var invList : this.priorityInventory.values()) {
                    for (final var inv : invList) {
                        if (this.isQueuedForRemoval(inv) || !isSticky(inv)) {
                            continue;
                        }

                        if (inv.isPreferredStorageFor(what, src)) {
                            stickyClaimed = true;
                            if (remaining > 0) {
                                remaining -= this.insertInto(inv, what, remaining, type, src);
                            }
                        }
                    }
                }
            }

            if (!stickyClaimed) {
                // The mount that took this key last is asked first among its priority, while it still prefers
                // it: any preferred mount of one priority may go first, and on a network of many cells this
                // spares asking every one of them. The priorities above it are looked at first, as ever.
                final LastTaker hint = this.anyStickyMounts ? null : this.lastTaker.get(what);
                for (final var invList : this.priorityInventory.values()) {
                    if (remaining <= 0) {
                        break;
                    }
                    this.secondPassInventories.clear();

                    MEStorage asked = null;
                    if (hint != null && hint.level() == invList) {
                        if (!this.isQueuedForRemoval(hint.storage()) && !voidsOverflow(hint.storage())
                                && hint.storage().isPreferredStorageFor(what, src)) {
                            asked = hint.storage();
                            final long taken = this.insertInto(asked, what, remaining, type, src);
                            remaining -= taken;
                            if (taken == 0) {
                                this.lastTaker.remove(what);
                            }
                        } else {
                            this.lastTaker.remove(what);
                        }
                    }

                    // First give every inventory a chance to accept the item if it's preferred storage for it.
                    final var ii = invList.iterator();
                    while (ii.hasNext() && remaining > 0) {
                        final var inv = ii.next();

                        if (inv == asked || this.isQueuedForRemoval(inv) || isSticky(inv)) {
                            continue; // sticky mounts already had their exclusive pass above
                        }

                        if (inv.isPreferredStorageFor(what, src)) {
                            remaining -= this.taken(inv, invList, what, remaining, type, src);
                        } else {
                            this.secondPassInventories.add(inv);
                        }
                    }

                    // Then give every remaining inventory a chance.
                    for (final var inv : this.secondPassInventories) {
                        if (remaining <= 0) {
                            break;
                        }

                        if (this.isQueuedForRemoval(inv)) {
                            continue;
                        }

                        remaining -= this.taken(inv, invList, what, remaining, type, src);
                    }
                }
            }
        } finally {
            this.mountsInUse = false;
        }

        this.flushQueuedOperations();

        return amount - remaining;
    }

    @Override
    public long extract(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
        if (this.mountsInUse) {
            return 0; // Prevent recursive use
        }
        if (this.denied(source, SecurityPermissions.EXTRACT)) {
            return 0;
        }

        long extracted = 0L;

        this.mountsInUse = true;
        try {
            // Non-sticky mounts are drained first...
            for (final var invList : this.priorityInventory.descendingMap().values()) {
                final var ii = invList.iterator();
                while (ii.hasNext() && extracted < amount) {
                    final var inv = ii.next();

                    if (this.isQueuedForRemoval(inv) || isSticky(inv)) {
                        continue;
                    }

                    extracted += this.extractFrom(inv, invList, what, amount - extracted, mode, source);
                }
            }

            // ...Sticky Card mounts (AE2UD-specific, see CONTRACT.md §10) are only touched once nothing else could
            // supply the rest, mirroring the old NetworkInventoryHandler's separate stickyPriorityInventory pass,
            // which was likewise appended after the regular descending-priority extraction.
            if (extracted < amount) {
                for (final var invList : this.priorityInventory.descendingMap().values()) {
                    final var ii = invList.iterator();
                    while (ii.hasNext() && extracted < amount) {
                        final var inv = ii.next();

                        if (this.isQueuedForRemoval(inv) || !isSticky(inv)) {
                            continue;
                        }

                        extracted += this.extractFrom(inv, invList, what, amount - extracted, mode, source);
                    }
                }
            }
        } finally {
            this.mountsInUse = false;
        }

        this.flushQueuedOperations();

        return extracted;
    }

    /**
     * @return true if {@code inv} has the Sticky Card installed. Sticky is an AE2UD-specific mount option (see
     *         CONTRACT.md §10) with no upstream equivalent, so it's deliberately not part of {@link MEStorage}
     *         itself - only {@link MEInventoryHandler} (and its {@link DriveWatcher} subclass) can carry it.
     */
    /** Counted once and then remembered, since mounting and carding are both far rarer than inserting. */
    private boolean hasStickyMounts() {
        if (!this.stickyMountsKnown) {
            this.anyStickyMounts = false;

            for (final var invList : this.priorityInventory.values()) {
                for (final var inv : invList) {
                    if (isSticky(inv)) {
                        this.anyStickyMounts = true;
                        break;
                    }
                }
            }

            this.stickyMountsKnown = true;
        }

        return this.anyStickyMounts;
    }

    /** Whether that mount says when it changes, or has to be watched by whoever moves things into it. */
    private static boolean reportsForItself(final MEStorage inv) {
        return inv instanceof IStorageChangeSource source && source.reportsChanges();
    }

    private static boolean voidsOverflow(final MEStorage inv) {
        return inv instanceof MEInventoryHandler handler && handler.voidsOverflow();
    }

    private static boolean isSticky(final MEStorage inv) {
        return inv instanceof MEInventoryHandler handler && handler.isSticky();
    }

    @Override
    public void getAvailableStacks(final KeyCounter out) {
        if (this.mountsInUse) {
            return; // Prevent recursive use
        }

        this.mountsInUse = true;
        try {
            for (final var i : this.priorityInventory.values()) {
                for (final var j : i) {
                    j.getAvailableStacks(out);
                }
            }
        } finally {
            this.mountsInUse = false;
        }
    }

    @Override
    public boolean isEmpty() {
        if (this.mountsInUse) {
            return true; // As getAvailableStacks: a recursive use lists nothing
        }

        this.mountsInUse = true;
        try {
            for (final var i : this.priorityInventory.values()) {
                for (final var j : i) {
                    if (!j.isEmpty()) {
                        return false;
                    }
                }
            }
            return true;
        } finally {
            this.mountsInUse = false;
        }
    }

    @Override
    public ITextComponent getDescription() {
        return new TextComponentString("Network Storage");
    }

    private void flushQueuedOperations() {
        Preconditions.checkState(!this.mountsInUse);
        final var queuedOperations = this.queuedOperations;
        if (queuedOperations != null) {
            this.queuedOperations = null;
            for (final var op : queuedOperations) {
                if (op instanceof MountOperation mountOp) {
                    this.mount(mountOp.priority(), mountOp.storage());
                } else if (op instanceof UnmountOperation unmountOp) {
                    this.unmount(unmountOp.storage());
                } else {
                    throw new IllegalStateException("Unknown operation: " + op);
                }
            }
        }
    }

    private boolean isQueuedForRemoval(final MEStorage inv) {
        if (this.queuedOperations != null) {
            for (final var queuedOperation : this.queuedOperations) {
                if (queuedOperation instanceof UnmountOperation unmountOperation && unmountOperation.storage() == inv) {
                    return true;
                }
            }
        }
        return false;
    }

    private interface QueuedOperation {
    }

    @Desugar
    private record MountOperation(int priority, MEStorage storage) implements QueuedOperation {
    }

    @Desugar
    private record UnmountOperation(MEStorage storage) implements QueuedOperation {
    }

    @Desugar
    private record LastTaker(MEStorage storage, List<MEStorage> level) {
    }
}
