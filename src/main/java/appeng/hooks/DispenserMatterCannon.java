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

package appeng.hooks;


import appeng.api.util.AEPartLocation;
import appeng.items.tools.powered.ToolMatterCannon;
import appeng.util.Platform;
import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;


public final class DispenserMatterCannon extends BehaviorDefaultDispenseItem {

    @Override
    protected ItemStack dispenseStack(final IBlockSource dispenser, ItemStack dispensedItem) {
        final Item i = dispensedItem.getItem();
        if (i instanceof ToolMatterCannon) {
            final EnumFacing enumfacing = dispenser.getBlockState().getValue(BlockDispenser.FACING);
            AEPartLocation dir = AEPartLocation.INTERNAL;
            for (final AEPartLocation d : AEPartLocation.SIDE_LOCATIONS) {
                if (enumfacing.getXOffset() == d.xOffset && enumfacing.getYOffset() == d.yOffset && enumfacing.getZOffset() == d.zOffset) {
                    dir = d;
                }
            }

            final ToolMatterCannon tm = (ToolMatterCannon) i;

            final World w = dispenser.getWorld();
            if (w instanceof WorldServer) {
                final EntityPlayer p = Platform.getPlayer((WorldServer) w);
                Platform.configurePlayer(p, dir, dispenser.getBlockTileEntity());

                // Up or down, a shot from the eyes would start above the dispenser and go down through it.
                final Vec3d front = new Vec3d(dir.xOffset, dir.yOffset == 0 ? 0 : dir.yOffset - p.getEyeHeight(), dir.zOffset);

                p.setHeldItem(EnumHand.MAIN_HAND, dispensedItem);
                try {
                    // It fires in place; what the hand holds afterwards need not be this cannon.
                    tm.shoot(w, p, EnumHand.MAIN_HAND, front);
                } finally {
                    p.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
                }
            }
        }
        return dispensedItem;
    }
}
