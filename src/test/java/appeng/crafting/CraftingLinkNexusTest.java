/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2026 AE2UD contributors
 *
 * Applied Energistics 2 is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package appeng.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.NBTTagCompound;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.util.WorldCoord;
import appeng.me.cache.CraftingGridCache;
import appeng.me.cluster.implementations.CraftingCPUCluster;

class CraftingLinkNexusTest {

    private static ICraftingRequester requester() {
        return (ICraftingRequester) Proxy.newProxyInstance(CraftingLinkNexusTest.class.getClassLoader(),
                new Class<?>[] { ICraftingRequester.class, IGridHost.class }, (proxy, method, args) -> {
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    return null;
                });
    }

    @Test
    void theMachineThatAskedIsRecognisedWhenItLeavesTheGrid() {
        final NBTTagCompound data = new NBTTagCompound();
        data.setString("CraftID", "test");
        data.setBoolean("req", true);
        final ICraftingRequester machine = requester();
        final CraftingLinkNexus nexus = new CraftingLinkNexus("test");
        nexus.add(new CraftingLink(data, machine));

        assertTrue(nexus.isMachine((IGridHost) machine));
        assertFalse(nexus.isMachine((IGridHost) requester()));
    }

    private static CraftingLink link(final boolean requested, final Object side) {
        final NBTTagCompound data = new NBTTagCompound();
        data.setString("CraftID", "test");
        data.setBoolean("req", requested);
        return requested ? new CraftingLink(data, (ICraftingRequester) side) : new CraftingLink(data, (ICraftingCPU) side);
    }

    /** A machine in {@code grid} that takes part in no job of its own. */
    private static ICraftingRequester requesterIn(final IGrid grid) {
        final IGridNode node = (IGridNode) Proxy.newProxyInstance(CraftingLinkNexusTest.class.getClassLoader(),
                new Class<?>[] { IGridNode.class }, (proxy, method, args) -> "getGrid".equals(method.getName()) ? grid : null);
        return (ICraftingRequester) Proxy.newProxyInstance(CraftingLinkNexusTest.class.getClassLoader(),
                new Class<?>[] { ICraftingRequester.class },
                (proxy, method, args) -> "getActionableNode".equals(method.getName()) ? node : null);
    }

    private static int ticksToDeath(final CraftingCPUCluster cpu) {
        final IGrid grid = (IGrid) Proxy.newProxyInstance(CraftingLinkNexusTest.class.getClassLoader(),
                new Class<?>[] { IGrid.class }, (proxy, method, args) -> null);
        final CraftingGridCache cache = new CraftingGridCache(grid);
        final CraftingLinkNexus nexus = new CraftingLinkNexus("test");
        nexus.add(link(true, requesterIn(grid)));
        nexus.add(link(false, cpu));

        int ticks = 1;
        while (!nexus.isDead(grid, cache)) {
            ticks++;
        }
        return ticks;
    }

    @Test
    void anOrderWaitsForACpuWhoseChunkUnloaded() {
        final CraftingCPUCluster gone = new CraftingCPUCluster(new WorldCoord(0, 0, 0), new WorldCoord(1, 0, 0));
        assertEquals(2, ticksToDeath(gone));

        final CraftingCPUCluster detached = new CraftingCPUCluster(new WorldCoord(0, 0, 0), new WorldCoord(1, 0, 0));
        detached.detach(null);
        assertEquals(61, ticksToDeath(detached));
    }
}
