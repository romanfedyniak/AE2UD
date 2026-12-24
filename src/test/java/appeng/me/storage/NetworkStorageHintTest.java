/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2026 AE2UD contributors
 *
 * Applied Energistics 2 is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package appeng.me.storage;


import java.util.List;

import javax.annotation.Nonnull;

import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.helpers.BaseActionSource;


/**
 * The mount that took a key last is asked first among its priority, which must not let a mount that destroys what
 * it is given go before those that keep it.
 */
public final class NetworkStorageHintTest {

    private static final AEKeyType TYPE = new TestKeyType();
    private static final AEKey KEY = new TestKey("cobblestone");
    private static final IActionSource SOURCE = new BaseActionSource();

    /** Holds up to {@code capacity} in all, and says it is where the key belongs. */
    private static class Box implements MEStorage {
        final long capacity;
        long held;
        int asked;

        Box(final long capacity) {
            this.capacity = capacity;
        }

        @Override
        public boolean isPreferredStorageFor(final AEKey what, final IActionSource source) {
            return true;
        }

        @Override
        public long insert(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
            this.asked++;
            final long inserted = Math.min(amount, this.capacity - this.held);
            if (mode == Actionable.MODULATE) {
                this.held += inserted;
            }
            return inserted;
        }

        @Override
        public long extract(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
            final long extracted = Math.min(amount, this.held);
            if (mode == Actionable.MODULATE) {
                this.held -= extracted;
            }
            return extracted;
        }

        @Override
        public void getAvailableStacks(final KeyCounter out) {
            if (this.held > 0) {
                out.add(KEY, this.held);
            }
        }
    }

    /** A trash can behind a storage bus. */
    private static final class Trash extends Box {
        Trash() {
            super(0);
        }

        @Override
        public long insert(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
            return amount;
        }
    }

    private static long insert(final NetworkStorage network, final long amount) {
        return network.insert(KEY, amount, Actionable.MODULATE, SOURCE);
    }

    private static void refills(final Box first, final MEStorage second) {
        final NetworkStorage network = new NetworkStorage();
        network.mount(0, first);
        network.mount(0, second);

        for (int i = 0; i < 20; i++) {
            insert(network, 10);
        }
        assertThat(first.held, is(100L));

        network.extract(KEY, 60, Actionable.MODULATE, SOURCE);
        final long left = first.held;
        assertThat(insert(network, 30), is(30L));
        assertThat(first.held, is(left + 30));
    }

    @Test
    public void aVoidCardIsAskedInItsPlace() {
        final MEInventoryHandler voiding = new MEInventoryHandler(new Box(100));
        voiding.setVoidOverflow(true);
        refills(new Box(100), voiding);
    }

    @Test
    public void aTrashCanIsAskedInItsPlace() {
        refills(new Box(100), new Trash());
    }

    @Test
    public void roomMadeBeforeTheRememberedMountIsFilledFirst() {
        refills(new Box(100), new Box(1000));
    }

    @Test
    public void theMountThatTookTheKeyIsAskedFirst() {
        final NetworkStorage network = new NetworkStorage();
        final Box full = new Box(0);
        final Box open = new Box(1000);
        network.mount(0, full);
        network.mount(0, open);

        for (int i = 0; i < 20; i++) {
            insert(network, 10);
            network.extract(KEY, 5, Actionable.MODULATE, SOURCE);
        }
        assertThat(open.held, is(100L));
        assertThat(full.asked, is(1));
    }

    private static final class TestKey extends AEKey {
        private final String name;

        private TestKey(final String name) {
            this.name = name;
        }

        @Override
        public AEKeyType getType() {
            return TYPE;
        }

        @Override
        public ResourceLocation getId() {
            return new ResourceLocation("test", this.name);
        }

        @Override
        public Object getPrimaryKey() {
            return this.name;
        }

        @Override
        public AEKey dropSecondary() {
            return this;
        }

        @Override
        public void toTag(final NBTTagCompound tag) {
        }

        @Override
        public void writeToPacket(final ByteBuf data) {
        }

        @Override
        protected ITextComponent computeDisplayName() {
            return new TextComponentString(this.name);
        }

        @Override
        public void addDrops(final long amount, final List<ItemStack> drops, @Nonnull final World world,
                @Nonnull final BlockPos pos) {
        }
    }

    private static final class TestKeyType extends AEKeyType {
        private TestKeyType() {
            super(new ResourceLocation("test", "keys"), TestKey.class, new TextComponentString("keys"));
        }

        @Override
        public AEKey readFromPacket(@Nonnull final ByteBuf input) {
            throw new UnsupportedOperationException();
        }

        @Override
        public AEKey loadKeyFromTag(@Nonnull final NBTTagCompound tag) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ResourceLocation getButtonTexture() {
            return new ResourceLocation("test", "button");
        }

        @Override
        public ItemStack getButtonIcon() {
            return ItemStack.EMPTY;
        }
    }
}
