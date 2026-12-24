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

package appeng.core.sync;


import appeng.core.sync.packets.*;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;


public class AppEngPacketHandlerBase {
    private static final Map<Class<? extends AppEngPacket>, PacketTypes> REVERSE_LOOKUP = new HashMap<>();

    public enum PacketTypes {
        PACKET_COMPASS_REQUEST(PacketCompassRequest.class),

        PACKET_COMPASS_RESPONSE(PacketCompassResponse.class),

        PACKET_INVENTORY_ACTION(PacketInventoryAction.class),

        PACKET_ME_INVENTORY_UPDATE(PacketMEInventoryUpdate.class),


        PACKET_CONFIG_BUTTON(PacketConfigButton.class),

        PACKET_LIGHTNING(PacketLightning.class),

        PACKET_MATTER_CANNON(PacketMatterCannon.class),

        PACKET_MOCK_EXPLOSION(PacketMockExplosion.class),

        PACKET_VALUE_CONFIG(PacketValueConfig.class),

        PACKET_TRANSITION_EFFECT(PacketTransitionEffect.class),

        PACKET_PROGRESS_VALUE(PacketProgressBar.class),

        PACKET_CLICK(PacketClick.class),

        PACKET_SWITCH_GUIS(PacketSwitchGuis.class),

        PACKET_SET_AMOUNT(PacketSetAmount.class),

        PACKET_SWAP_SLOTS(PacketSwapSlots.class),

        PACKET_PATTERN_SLOT(PacketPatternSlot.class),

        PACKET_RECIPE_JEI(PacketJEIRecipe.class),

        PACKET_TARGET_ITEM(PacketTargetItemStack.class),


        PACKET_CRAFTING_REQUEST(PacketCraftRequest.class),

        PACKET_ASSEMBLER_ANIMATION(PacketAssemblerAnimation.class),

        PACKET_COMPRESSED_NBT(PacketCompressedNBT.class),

        PACKET_PAINTED_ENTITY(PacketPaintedEntity.class),


        PACKET_INFORM_PLAYER(PacketInformPlayer.class),

        PACKET_CRAFTING_CPUS_UPDATE(PacketCraftingCPUsUpdate.class),

        PACKET_TERMINAL_KEYBIND(PacketTerminalUse.class),

        PACKET_TERMINAL_PINS(PacketTerminalPins.class),

        PACKET_CRAFTING_TOAST(PacketCraftingToast.class),

        PACKET_COLOR_APPLICATOR_SELECT_COLOR(PacketColorApplicatorSelectColor.class),

        PACKET_CABLE_BUS_LANDING_PARTICLE(PacketCableBusLandingParticle.class),

        PACKET_CRAFTING_PLAN_TREE(PacketCraftingPlanTree.class),

        PACKET_LOCATE_MACHINE(PacketLocateMachine.class),

        PACKET_HIGHLIGHT_BLOCKS(PacketHighlightBlocks.class),

        PACKET_TERMINAL_MODE(PacketSwitchTerminalMode.class),

        PACKET_CRAFT_PRIORITY(PacketCraftPriority.class),

        PACKET_NETWORK_PICK_BLOCK(PacketNetworkPickBlock.class),

        PACKET_NETWORK_INGREDIENT(PacketNetworkIngredient.class),

        PACKET_PATTERN_UPLOAD(PacketPatternUpload.class),

        PACKET_CLEAR_COMPASS_CACHE(PacketClearCompassCache.class),

        PACKET_NETWORK_VISUALISER(PacketNetworkVisualiser.class),

        PACKET_CELL_VIEW_REQUEST(PacketCellViewRequest.class),

        PACKET_CELL_VIEW_CONTENTS(PacketCellViewContents.class),

        PACKET_CHANNEL_TIERS(PacketChannelTiers.class),

        PACKET_MULTIBLOCK_LIMITS(PacketMultiblockLimits.class),

        PACKET_AUTO_EXPORT_SIDE(PacketAutoExportSide.class),

        PACKET_WIRELESS_TOGGLE(PacketWirelessToggle.class),

        ;

        /**
         * What only the server ever sends. A client that names one of these is refused before the constructor
         * reads anything: they trust the server about how much there is to unpack.
         */
        private static final Set<PacketTypes> CLIENT_BOUND = EnumSet.of(PACKET_COMPASS_RESPONSE,
                PACKET_ME_INVENTORY_UPDATE, PACKET_LIGHTNING, PACKET_MATTER_CANNON, PACKET_MOCK_EXPLOSION,
                PACKET_TRANSITION_EFFECT, PACKET_ASSEMBLER_ANIMATION, PACKET_COMPRESSED_NBT, PACKET_PAINTED_ENTITY,
                PACKET_INFORM_PLAYER, PACKET_CRAFTING_CPUS_UPDATE, PACKET_CRAFTING_TOAST,
                PACKET_CABLE_BUS_LANDING_PARTICLE, PACKET_CRAFTING_PLAN_TREE, PACKET_HIGHLIGHT_BLOCKS,
                PACKET_CLEAR_COMPASS_CACHE, PACKET_NETWORK_VISUALISER, PACKET_CELL_VIEW_CONTENTS,
                PACKET_CHANNEL_TIERS, PACKET_MULTIBLOCK_LIMITS);

        private final Class<? extends AppEngPacket> packetClass;
        private final Constructor<? extends AppEngPacket> packetConstructor;

        PacketTypes(final Class<? extends AppEngPacket> c) {
            this.packetClass = c;

            Constructor<? extends AppEngPacket> x = null;
            try {
                x = this.packetClass.getConstructor(ByteBuf.class);
            } catch (final NoSuchMethodException ignored) {
            } catch (final SecurityException ignored) {
            }

            this.packetConstructor = x;
            REVERSE_LOOKUP.put(this.packetClass, this);

            if (this.packetConstructor == null) {
                throw new IllegalStateException("Invalid Packet Class " + c + ", must be constructable on DataInputStream");
            }
        }

        public static PacketTypes getPacket(final int id) {
            return (values())[id];
        }

        static PacketTypes getID(final Class<? extends AppEngPacket> c) {
            return REVERSE_LOOKUP.get(c);
        }

        public AppEngPacket parsePacket(final ByteBuf in) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException {
            return this.parsePacket(in, FMLCommonHandler.instance().getEffectiveSide());
        }

        /** @param receiver the side the packet has arrived at. */
        public AppEngPacket parsePacket(final ByteBuf in, final Side receiver) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException {
            if (receiver.isServer() && CLIENT_BOUND.contains(this)) {
                throw new IllegalArgumentException(this + " only goes from the server to a client");
            }
            return this.packetConstructor.newInstance(in);
        }
    }
}
