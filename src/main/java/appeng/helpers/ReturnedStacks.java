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

import java.util.function.Supplier;

import javax.annotation.Nullable;

import appeng.api.behaviors.GenericInternalInventory;
import appeng.api.config.Actionable;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridStorage;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.networking.storage.IStorageWatcherNode;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import appeng.me.storage.DelegatingMEInventory;

/**
 * Tells what machines push into an interface: "lock until the result returns" waits for exactly this. The handlers
 * they push through are built by whoever registered a view for that capability, an addon's as well, and put what they
 * take into the network or into the slots, so both are wrapped before a handler is built over them.
 */
final class ReturnedStacks {

    interface Receiver {
        void onReturned(AEKey what, long amount);
    }

    private ReturnedStacks() {
    }

    private static long told(final Receiver receiver, final AEKey what, final long inserted, final Actionable mode) {
        if (inserted > 0 && mode == Actionable.MODULATE) {
            receiver.onReturned(what, inserted);
        }
        return inserted;
    }

    static final class Slots implements GenericInternalInventory {

        private final GenericInternalInventory slots;
        private final Receiver receiver;

        Slots(final GenericInternalInventory slots, final Receiver receiver) {
            this.slots = slots;
            this.receiver = receiver;
        }

        @Override
        public long insert(final int slot, final AEKey what, final long amount, final Actionable mode) {
            return told(this.receiver, what, this.slots.insert(slot, what, amount, mode), mode);
        }

        @Override
        public long insert(final AEKey what, final long amount, final Actionable mode) {
            return told(this.receiver, what, this.slots.insert(what, amount, mode), mode);
        }

        @Override
        public int size() {
            return this.slots.size();
        }

        @Nullable
        @Override
        public GenericStack getStack(final int slot) {
            return this.slots.getStack(slot);
        }

        @Nullable
        @Override
        public AEKey getKey(final int slot) {
            return this.slots.getKey(slot);
        }

        @Override
        public long getAmount(final int slot) {
            return this.slots.getAmount(slot);
        }

        @Override
        public long getCapacity(final AEKey what) {
            return this.slots.getCapacity(what);
        }

        @Override
        public void setStack(final int slot, @Nullable final GenericStack stack) {
            this.slots.setStack(slot, stack);
        }

        @Override
        public long extract(final int slot, final AEKey what, final long amount, final Actionable mode) {
            return this.slots.extract(slot, what, amount, mode);
        }

        @Override
        public long extract(final AEKey what, final long amount, final Actionable mode) {
            return this.slots.extract(what, amount, mode);
        }
    }

    /** The network behind the interface; the wrapper is kept for as long as the network stays the same. */
    static final class Network implements Supplier<IStorageService> {

        private final Supplier<IStorageService> network;
        private final Receiver receiver;
        @Nullable
        private Service last;

        Network(final Supplier<IStorageService> network, final Receiver receiver) {
            this.network = network;
            this.receiver = receiver;
        }

        @Nullable
        @Override
        public IStorageService get() {
            final IStorageService service = this.network.get();
            if (service == null) {
                this.last = null;
                return null;
            }
            Service wrapped = this.last;
            if (wrapped == null || wrapped.service != service) {
                wrapped = new Service(service, this.receiver);
                this.last = wrapped;
            }
            return wrapped;
        }
    }

    private static final class Storage extends DelegatingMEInventory {

        private final Receiver receiver;

        private Storage(final MEStorage storage, final Receiver receiver) {
            super(storage);
            this.receiver = receiver;
        }

        @Override
        public long insert(final AEKey what, final long amount, final Actionable mode, final IActionSource source) {
            return told(this.receiver, what, super.insert(what, amount, mode, source), mode);
        }

        @Override
        public boolean isEmpty() {
            return this.getDelegate().isEmpty();
        }
    }

    private static final class Service implements IStorageService {

        private final IStorageService service;
        private final MEStorage inventory;

        private Service(final IStorageService service, final Receiver receiver) {
            this.service = service;
            this.inventory = new Storage(service.getInventory(), receiver);
        }

        @Override
        public MEStorage getInventory() {
            return this.inventory;
        }

        @Override
        public KeyCounter getCachedInventory() {
            return this.service.getCachedInventory();
        }

        @Override
        public void addGlobalStorageProvider(final IStorageProvider provider) {
            this.service.addGlobalStorageProvider(provider);
        }

        @Override
        public void removeGlobalStorageProvider(final IStorageProvider provider) {
            this.service.removeGlobalStorageProvider(provider);
        }

        @Override
        public void refreshNodeStorageProvider(final IGridNode node) {
            this.service.refreshNodeStorageProvider(node);
        }

        @Override
        public void refreshGlobalStorageProvider(final IStorageProvider provider) {
            this.service.refreshGlobalStorageProvider(provider);
        }

        @Override
        public void meter(final AEKey what, final IStorageWatcherNode node) {
            this.service.meter(what, node);
        }

        @Override
        public void stopMetering(final IStorageWatcherNode node) {
            this.service.stopMetering(node);
        }

        @Override
        public void invalidateCache() {
            this.service.invalidateCache();
        }

        @Override
        public void onUpdateTick() {
            this.service.onUpdateTick();
        }

        @Override
        public void removeNode(final IGridNode node, final IGridHost machine) {
            this.service.removeNode(node, machine);
        }

        @Override
        public void addNode(final IGridNode node, final IGridHost machine) {
            this.service.addNode(node, machine);
        }

        @Override
        public void onSplit(final IGridStorage storage) {
            this.service.onSplit(storage);
        }

        @Override
        public void onJoin(final IGridStorage storage) {
            this.service.onJoin(storage);
        }

        @Override
        public void populateGridStorage(final IGridStorage storage) {
            this.service.populateGridStorage(storage);
        }
    }
}
