/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2026 AE2UD contributors
 *
 * Applied Energistics 2 is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package appeng.core.worlddata;


import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import net.minecraftforge.common.config.Configuration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import appeng.me.GridStorage;


public final class StorageDataTest {

    private static final int THREADS = 4;
    private static final int GRIDS = 5000;

    @Test
    public void networksOfSeveralThreadsGetTheirOwnRecords() throws Exception {
        final StorageData data = new StorageData(new Configuration());
        final Set<Long> ids = ConcurrentHashMap.newKeySet();

        final ExecutorService workers = Executors.newFixedThreadPool(THREADS);
        try {
            final List<Future<?>> running = new ArrayList<>();
            for (int thread = 0; thread < THREADS; thread++) {
                running.add(workers.submit(() -> {
                    for (int i = 0; i < GRIDS; i++) {
                        final GridStorage storage = data.getNewGridStorage();
                        ids.add(storage.getID());
                        data.getGridStorage(-storage.getID() - 1);
                        data.destroyGridStorage(-storage.getID() - 1);
                    }
                }));
            }
            for (final Future<?> worker : running) {
                worker.get(60, TimeUnit.SECONDS);
            }
        } finally {
            workers.shutdownNow();
        }

        assertEquals(THREADS * GRIDS, ids.size());
    }
}
