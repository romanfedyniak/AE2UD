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

package appeng.container.implementations;


import java.util.Map;

import appeng.api.config.*;
import appeng.api.upgrades.CardTraits;
import appeng.container.guisync.GuiSync;
import appeng.parts.automation.PartFormationPlane;
import appeng.util.Platform;
import net.minecraft.entity.player.InventoryPlayer;


public class ContainerFormationPlane extends ContainerUpgradeable {

    @GuiSync(6)
    public YesNo placeMode;

    @GuiSync(8)
    public PlaneMode planeMode = PlaneMode.PASSIVE;

    @GuiSync(5)
    public YesNo craftingMode = YesNo.NO;

    /**
     * How much of each configured key the network holds, as {@code slot=amount} pairs. Only an active
     * plane takes what it places from the network, so only then is the number worth showing.
     */
    @GuiSync(11)
    public String stored = "";

    private int ticksToStoredRefresh = 0;

    public ContainerFormationPlane(final InventoryPlayer ip, final PartFormationPlane te) {
        super(ip, te);
    }

    @Override
    protected int getHeight() {
        return 251;
    }

    @Override
    protected void setupConfig() {
        this.setupExpandableConfig(2, 9, 5);
        this.setupUpgrades();
    }

    @Override
    public int availableUpgrades() {
        return 5;
    }

    @Override
    public void detectAndSendChanges() {
        this.verifyPermissions(SecurityPermissions.BUILD, false);

        if (Platform.isServer()) {
            this.setFuzzyMode((FuzzyMode) this.getUpgradeable().getConfigManager().getSetting(Settings.FUZZY_MODE));
            this.setPlaceMode((YesNo) this.getUpgradeable().getConfigManager().getSetting(Settings.PLACE_BLOCK));
            this.planeMode = (PlaneMode) this.getUpgradeable().getConfigManager().getSetting(Settings.PLANE_MODE);
            this.craftingMode = (YesNo) this.getUpgradeable().getConfigManager().getSetting(Settings.CRAFT_ONLY);

            if (this.planeMode != PlaneMode.ACTIVE) {
                this.stored = "";
                this.ticksToStoredRefresh = 0;
            } else if (--this.ticksToStoredRefresh <= 0) {
                this.ticksToStoredRefresh = StoredAmounts.REFRESH_TICKS;
                this.stored = StoredAmounts.read(((PartFormationPlane) this.getUpgradeable()).getProxy(),
                        this.getUpgradeable().getInventoryByName("config"));
            }
        }

        this.standardDetectAndSendChanges();
    }

    @Override
    public boolean isSlotEnabled(final int idx) {
        final int upgrades = this.getUpgradeable().getInstalledPoints(CardTraits.CAPACITY);

        return upgrades > idx;
    }

    public YesNo getPlaceMode() {
        return this.placeMode;
    }

    public PlaneMode getPlaneMode() {
        return this.planeMode;
    }

    /** What the network holds for each configured slot, keyed by slot index; empty unless the plane is active. */
    public Map<Integer, Long> getStoredAmounts() {
        return StoredAmounts.parse(this.stored);
    }

    public YesNo getCraftingMode() {
        return this.craftingMode;
    }

    private void setPlaceMode(final YesNo placeMode) {
        this.placeMode = placeMode;
    }
}
