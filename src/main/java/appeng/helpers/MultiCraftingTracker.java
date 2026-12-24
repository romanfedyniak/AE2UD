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

package appeng.helpers;


import appeng.api.AEApi;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.crafting.CraftingSubmitErrorCode;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.util.InventoryAdaptor;
import com.google.common.collect.ImmutableSet;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;


public class MultiCraftingTracker {

    private final int size;
    private final ICraftingRequester owner;
    /** What the machine orders at. Read at each submit rather than kept, so the setting takes at once. */
    private final ICraftPriorityTarget priority;

    private Future<ICraftingJob>[] jobs = null;
    private ICraftingLink[] links = null;
    /** Which of {@link #jobs} are finished plans that only wait for a CPU to be free. */
    private boolean[] waiting = null;
    /**
     * Per slot, the world time before which no new calculation is started, and how many orders in a row came to
     * nothing. A slot asking for something it cannot get used to recalculate the whole plan every time it was
     * asked; the wait doubles with each failure, up to {@link #MAX_BACKOFF}, and a submitted job ends it.
     */
    private long[] retryAt = null;
    private int[] failures = null;

    private static final long FIRST_BACKOFF = 20;
    private static final long MAX_BACKOFF = 600;

    public MultiCraftingTracker(final ICraftingRequester o, final int size, final ICraftPriorityTarget priority) {
        this.owner = o;
        this.size = size;
        this.priority = priority;
    }

    public void readFromNBT(final NBTTagCompound extra) {
        for (int x = 0; x < this.size; x++) {
            final NBTTagCompound link = extra.getCompoundTag("links-" + x);

            if (link != null && !link.isEmpty()) {
                this.setLink(x, AEApi.instance().storage().loadCraftingLink(link, this.owner));
            }
        }
    }

    public void writeToNBT(final NBTTagCompound extra) {
        for (int x = 0; x < this.size; x++) {
            final ICraftingLink link = this.getLink(x);

            if (link != null) {
                final NBTTagCompound ln = new NBTTagCompound();
                link.writeToNBT(ln);
                extra.setTag("links-" + x, ln);
            }
        }
    }

    /** For a destination that is an inventory: it takes the result only if the whole stack fits. */
    public boolean handleCrafting(final int x, final long itemToCraft, final AEKey what, final InventoryAdaptor d, final World w, final IGrid g, final ICraftingGrid cg, final IActionSource mySrc) {
        if (!(what instanceof AEItemKey itemKey)) {
            return false;
        }

        return this.handleCrafting(x, itemToCraft, what,
                () -> d.simulateAdd(itemKey.toStack((int) Math.min(itemToCraft, Integer.MAX_VALUE))).isEmpty(),
                w, g, cg, mySrc);
    }

    /**
     * @param destinationAccepts whether whatever ordered this can still receive the result. Asked only when a
     * job is about to be started or submitted, since answering it can be as dear as simulating the delivery.
     */
    public boolean handleCrafting(final int x, final long itemToCraft, final AEKey what, final BooleanSupplier destinationAccepts, final World w, final IGrid g, final ICraftingGrid cg, final IActionSource mySrc) {
        if (this.getLink(x) != null) {
            return false;
        }

        final Future<ICraftingJob> craftingJob = this.getJob(x);

        if (craftingJob == null) {
            if (this.retryAt != null && w.getTotalWorldTime() < this.retryAt[x]) {
                return false;
            }
            if (destinationAccepts.getAsBoolean()) {
                this.setJob(x, cg.beginCraftingJob(w, g, mySrc, new GenericStack(what, itemToCraft), null));
            }
            return false;
        }

        try {
            if (!craftingJob.isDone()) {
                return false;
            }

            final ICraftingJob job = craftingJob.get();

            if (job != null && !this.isStillWanted(x, job.getOutput(), what, itemToCraft)) {
                this.setJob(x, null);
                return false;
            }
            if (this.isWaiting(x) && w.getTotalWorldTime() < this.retryAt[x]) {
                return false;
            }

            if (job != null && destinationAccepts.getAsBoolean()) {
                final ICraftingSubmitResult submitted = cg.submitJob(job, this.owner, null, false, mySrc,
                        this.priority.getCraftPriority());
                final ICraftingLink link = submitted.link();

                if (link != null) {
                    this.setJob(x, null);
                    this.setLink(x, link);
                    this.backOff(x, w, false);

                    return true;
                }

                // A plan that only lacked a free CPU is still good: it is offered again rather than worked out
                // again. Taking its ingredients checks that they are still there.
                if (waitsForCpu(submitted.errorCode()) && !job.isSimulation()) {
                    this.keepWaiting(x, w);
                    return false;
                }
                this.setJob(x, null);
                this.backOff(x, w, true);
            } else if (job == null) {
                this.setJob(x, null);
                this.backOff(x, w, true);
            }
        } catch (final InterruptedException e) {
            // :P
        } catch (final ExecutionException | CancellationException e) {
            // A calculation that threw or was cancelled is over: kept, it held the slot busy for good.
            this.setJob(x, null);
            this.backOff(x, w, true);
        }

        return false;
    }

    private static boolean waitsForCpu(@Nullable final CraftingSubmitErrorCode code) {
        return code == CraftingSubmitErrorCode.NO_CPU_FOUND || code == CraftingSubmitErrorCode.NO_SUITABLE_CPU_FOUND
                || code == CraftingSubmitErrorCode.CPU_BUSY || code == CraftingSubmitErrorCode.CPU_OFFLINE;
    }

    /**
     * The machine may have been set to something else since the plan was asked for. A plan just finished may come out
     * larger than what is lacking by now, as an export bus asks for what is left of its operations; one that waited
     * for a CPU is weighed again.
     */
    private boolean isStillWanted(final int slot, final GenericStack planned, final AEKey what, final long amount) {
        return planned != null && planned.what().equals(what) && (!this.isWaiting(slot) || planned.amount() <= amount);
    }

    private boolean isWaiting(final int slot) {
        return this.waiting != null && this.waiting[slot];
    }

    private void keepWaiting(final int slot, final World w) {
        if (this.waiting == null) {
            this.waiting = new boolean[this.size];
        }
        this.waiting[slot] = true;
        this.makeRetries();
        this.retryAt[slot] = w.getTotalWorldTime() + FIRST_BACKOFF;
    }

    /** What the plan was for has come another way, or is not asked for any more. A calculation under way goes on. */
    void dropWaitingPlan(final int slot) {
        if (this.isWaiting(slot)) {
            this.setJob(slot, null);
        }
    }

    private void makeRetries() {
        if (this.failures == null) {
            this.failures = new int[this.size];
            this.retryAt = new long[this.size];
        }
    }

    private void backOff(final int slot, final World w, final boolean failed) {
        if (!failed) {
            if (this.failures != null) {
                this.failures[slot] = 0;
                this.retryAt[slot] = 0;
            }
            return;
        }

        this.makeRetries();
        final int n = Math.min(this.failures[slot]++, 10);
        this.retryAt[slot] = w.getTotalWorldTime() + Math.min(FIRST_BACKOFF << n, MAX_BACKOFF);
    }

    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        if (this.links == null) {
            return ImmutableSet.of();
        }

        return ImmutableSet.copyOf(new NonNullArrayIterator<>(this.links));
    }

    public void jobStateChange(final ICraftingLink link) {
        if (this.links != null) {
            for (int x = 0; x < this.links.length; x++) {
                if (this.links[x] == link) {
                    this.setLink(x, null);
                    return;
                }
            }
        }
    }

    int getSlot(final ICraftingLink link) {
        if (this.links != null) {
            for (int x = 0; x < this.links.length; x++) {
                if (this.links[x] == link) {
                    return x;
                }
            }
        }

        return -1;
    }

    void cancel() {
        if (this.links != null) {
            for (final ICraftingLink l : this.links) {
                if (l != null) {
                    l.cancel();
                }
            }

            this.links = null;
        }

        if (this.jobs != null) {
            for (final Future<ICraftingJob> l : this.jobs) {
                if (l != null) {
                    l.cancel(true);
                }
            }

            this.jobs = null;
            this.waiting = null;
        }
    }

    /** A plan that only waits for a CPU leaves the slot free to be filled some other way meanwhile. */
    boolean isBusy(final int slot) {
        return this.getLink(slot) != null || this.getJob(slot) != null && !this.isWaiting(slot);
    }

    private ICraftingLink getLink(final int slot) {
        if (this.links == null) {
            return null;
        }

        return this.links[slot];
    }

    private void setLink(final int slot, final ICraftingLink l) {
        if (this.links == null) {
            this.links = new ICraftingLink[this.size];
        }

        this.links[slot] = l;

        boolean hasStuff = false;
        for (int x = 0; x < this.links.length; x++) {
            final ICraftingLink g = this.links[x];

            if (g == null || g.isCanceled() || g.isDone()) {
                this.links[x] = null;
            } else {
                hasStuff = true;
            }
        }

        if (!hasStuff) {
            this.links = null;
        }
    }

    private Future<ICraftingJob> getJob(final int slot) {
        if (this.jobs == null) {
            return null;
        }

        return this.jobs[slot];
    }

    private void setJob(final int slot, final Future<ICraftingJob> l) {
        if (this.jobs == null) {
            this.jobs = new Future[this.size];
        }

        this.jobs[slot] = l;
        if (this.waiting != null) {
            this.waiting[slot] = false;
        }

        boolean hasStuff = false;

        for (final Future<ICraftingJob> job : this.jobs) {
            if (job != null) {
                hasStuff = true;
            }
        }

        if (!hasStuff) {
            this.jobs = null;
        }
    }
}
