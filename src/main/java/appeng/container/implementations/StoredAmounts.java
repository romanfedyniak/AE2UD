/*
 * This file is part of Applied Energistics 2.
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

package appeng.container.implementations;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import net.minecraftforge.items.IItemHandler;


/**
 * How much of each key in a part's filter slots its network holds, for the slot tooltips. Sent to the
 * client as one string of {@code slot=amount} pairs, only for slots that carry a key.
 */
final class StoredAmounts {

    /**
     * How often the network is re-read. Amounts move constantly in a live network, and this is a
     * tooltip - half a second late is not wrong, and a packet every tick would be.
     */
    static final int REFRESH_TICKS = 10;

    private static final String SEPARATOR = ",";
    private static final String ASSIGN = "=";

    private StoredAmounts() {
    }

    static String read(final AENetworkProxy proxy, final IItemHandler config) {
        // A part cut off from its network still forms a grid of its own, and that grid honestly holds
        // nothing - so asking it gives "0" rather than an error. There is no number to report here, and
        // "Stored: 0" is a claim about the network that this part is in no position to make.
        if (!proxy.isActive()) {
            return "";
        }

        final KeyCounter inventory;
        try {
            inventory = proxy.getStorage().getCachedInventory();
        } catch (final GridAccessException e) {
            return "";
        }

        final List<String> entries = new ArrayList<>();
        for (int x = 0; x < config.getSlots(); x++) {
            final GenericStack configured = GenericStack.resolveItemStack(config.getStackInSlot(x));
            if (configured != null) {
                entries.add(x + ASSIGN + inventory.get(configured.what()));
            }
        }
        return String.join(SEPARATOR, entries);
    }

    static Map<Integer, Long> parse(final String stored) {
        final Map<Integer, Long> out = new HashMap<>();
        for (final String entry : stored.split(SEPARATOR)) {
            final int split = entry.indexOf(ASSIGN);
            if (split <= 0) {
                continue;
            }
            try {
                out.put(Integer.parseInt(entry.substring(0, split)), Long.parseLong(entry.substring(split + 1)));
            } catch (final NumberFormatException ignored) {
            }
        }
        return out;
    }
}
