/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2026 AE2UD contributors
 *
 * Applied Energistics 2 is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package appeng.helpers;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;

import appeng.api.behaviors.GenericInternalInventory;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.me.helpers.BaseActionSource;
import appeng.util.inv.GenericStackInv;

/** An addon's handler over an interface's stock knows nothing of the crafting lock; what it moves in counts all the same. */
public final class ReturnedStacksTest {

    private static final IActionSource SOURCE = new BaseActionSource();

    @BeforeAll
    public static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    public void whatGoesIntoASlotIsReturned() {
        final AEKey key = AEItemKey.of(new ItemStack(Items.APPLE));
        final AtomicLong returned = new AtomicLong();
        final GenericInternalInventory slots = new ReturnedStacks.Slots(new GenericStackInv(null, 2, what -> 10),
                (what, amount) -> returned.addAndGet(amount));

        slots.insert(0, key, 7, Actionable.SIMULATE);
        assertThat(returned.get(), is(0L));
        slots.insert(0, key, 7, Actionable.MODULATE);
        slots.insert(0, key, 7, Actionable.MODULATE);
        assertThat(returned.get(), is(10L));
        slots.extract(0, key, 5, Actionable.MODULATE);
        assertThat(returned.get(), is(10L));
    }

    @Test
    public void whatGoesIntoTheNetworkIsReturned() {
        final AEKey key = AEItemKey.of(new ItemStack(Items.APPLE));
        final AtomicLong returned = new AtomicLong();
        final MEStorage storage = new MEStorage() {
            @Override
            public long insert(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
                return amount / 2;
            }
        };
        final IStorageService service = (IStorageService) Proxy.newProxyInstance(
                ReturnedStacksTest.class.getClassLoader(), new Class<?>[] { IStorageService.class },
                (proxy, method, args) -> "getInventory".equals(method.getName()) ? storage : null);
        final ReturnedStacks.Network network = new ReturnedStacks.Network(() -> service,
                (what, amount) -> returned.addAndGet(amount));

        network.get().getInventory().insert(key, 8, Actionable.SIMULATE, SOURCE);
        assertThat(returned.get(), is(0L));
        network.get().getInventory().insert(key, 8, Actionable.MODULATE, SOURCE);
        assertThat(returned.get(), is(4L));
        assertThat(network.get(), sameInstance(network.get()));
    }
}
