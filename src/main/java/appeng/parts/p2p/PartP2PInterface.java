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

package appeng.parts.p2p;


import appeng.api.config.BlockingMode;
import appeng.api.implementations.tiles.ICraftingMachine;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.crafting.MachineIdentity;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.parts.IPartModel;
import appeng.api.parts.P2PTunnelModels;
import appeng.api.stacks.GenericStack;
import appeng.core.AppEng;
import appeng.core.settings.TickRates;
import appeng.helpers.DualityInterface;
import appeng.helpers.IInterfaceHost;
import appeng.helpers.ItemStackHelper;
import appeng.helpers.PendingExtras;
import appeng.items.parts.PartModels;
import appeng.me.GridAccessException;
import appeng.util.InventoryAdaptor;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;


/**
 * Lends an ME Interface's faces to somewhere else. The input stands in front of the interface and is what
 * the interface sees as a machine; every output stands in for the interface beside a machine of its own, so
 * one interface can drive as many machines as there are outputs.
 */
public class PartP2PInterface extends PartP2PTunnel<PartP2PInterface> implements ICraftingMachine, IGridTickable {

    private static final P2PTunnelModels MODELS = new P2PTunnelModels(new ResourceLocation(AppEng.MOD_ID, "part/p2p/p2p_tunnel_interface"));
    private static final float POWER_DRAIN = 2.0f;

    /** How many tunnels a chain may be followed back before the interface at its head is given up on. */
    private static final int MAX_CHAIN = 16;

    @PartModels
    public static List<IPartModel> getModels() {
        return MODELS.getModels();
    }

    /**
     * Output side: what the machine in front has not taken yet. One queue per tunnel rather than one for the
     * interface, so a machine that has backed up does not stop the interface feeding the other outputs.
     */
    private final List<ItemStack> waitingToSend = new ArrayList<>();
    private final PendingExtras pendingExtras = new PendingExtras();

    /** Input side: which output to try first, so consecutive pushes spread over the machines. */
    private int nextOutput;

    /** An output may face another tunnel's input; this stops a pair pointed at each other from recursing. */
    private boolean visiting;

    /**
     * The last pattern this output handed to its machine. Kept here rather than on the interface because
     * through a tunnel the interface has one face and many machines, and smart blocking has to know which
     * of them is running the recipe being offered.
     */
    private ICraftingPatternDetails lastRan;

    /**
     * Output side: the patterns this output turned away in tick {@link #refusedTick}. Whatever its machine refused
     * stays refused until the machine works on its next tick, but the crafting CPU offers the pattern again on
     * every pass it makes over its tasks within one tick, and each time the tunnel would simulate the insert into
     * every full machine behind it once more. Next tick they are all asked again.
     */
    private long refusedTick = -1;
    private final List<ICraftingPatternDetails> refused = new ArrayList<>(2);

    public PartP2PInterface(final ItemStack is) {
        super(is);
    }

    @Override
    public IPartModel getStaticModels() {
        return MODELS.getModel(this.isPowered(), this.isActive());
    }

    public float getPowerDrainPerTick() {
        return POWER_DRAIN;
    }

    // ------------------------------------------------------------------ the interface's side

    @Override
    public boolean acceptsPlans() {
        return !this.isOutput() && this.getProxy().isActive();
    }

    /**
     * Whether anything behind the outputs would take a plan for this pattern. {@link #acceptsPlans} answers
     * for the tunnel alone, which is enough for a push that can fail harmlessly but not for deciding where a
     * pattern lives.
     */
    public boolean hasPlanTakingOutput(final ICraftingPatternDetails patternDetails) {
        if (this.isOutput() || this.visiting) {
            return false;
        }

        this.visiting = true;
        try {
            for (final PartP2PInterface output : this.getOutputList()) {
                final ICraftingMachine machine = output.getFacingMachine();

                if (machine instanceof PartP2PInterface
                        ? ((PartP2PInterface) machine).hasPlanTakingOutput(patternDetails)
                        : machine != null && machine.acceptsPlans() && machine.canRun(patternDetails)) {
                    return true;
                }
            }

            return false;
        } finally {
            this.visiting = false;
        }
    }

    /**
     * Whether a machine that makes this pattern stands behind the outputs, busy or not: a push it refused is
     * then a busy machine's refusal, which the crafting CPU asks again the next tick. Told by
     * {@link #hasPlanTakingOutput}, which says no while the machines work, the CPU put the tunnel off for up to
     * a second after every craft, and fast machines behind it stood idle half the time.
     */
    public boolean hasMachineFor(final ICraftingPatternDetails patternDetails) {
        if (this.isOutput() || this.visiting) {
            return false;
        }

        this.visiting = true;
        try {
            for (final PartP2PInterface output : this.getOutputList()) {
                final ICraftingMachine machine = output.getFacingMachine();

                if (machine instanceof PartP2PInterface
                        ? ((PartP2PInterface) machine).hasMachineFor(patternDetails)
                        : machine != null && machine.canRun(patternDetails)) {
                    return true;
                }
            }

            return false;
        } finally {
            this.visiting = false;
        }
    }

    /** Whether any machine behind the outputs makes it; a plain block is left to {@link #accept}. */
    @Override
    public boolean canRun(final ICraftingPatternDetails patternDetails) {
        if (this.isOutput() || this.visiting) {
            return false;
        }

        this.visiting = true;
        try {
            for (final PartP2PInterface output : this.getOutputList()) {
                final ICraftingMachine machine = output.getFacingMachine();
                if (machine == null ? output.getFacingTile() != null : machine.canRun(patternDetails)) {
                    return true;
                }
            }

            return false;
        } finally {
            this.visiting = false;
        }
    }

    /**
     * Only if every machine that could be reached destroys such a container. The answer covers the whole
     * tunnel while the pattern lands in just one machine, so one output that would hand the container back
     * is enough to refuse - it would mint a bucket out of a fluid on every craft.
     */
    @Override
    public boolean acceptsFabricatedContainers() {
        if (this.isOutput() || this.visiting) {
            return false;
        }

        this.visiting = true;
        try {
            final List<PartP2PInterface> outputs = this.getOutputList();
            if (outputs.isEmpty()) {
                return false;
            }

            for (final PartP2PInterface output : outputs) {
                final ICraftingMachine machine = output.getFacingMachine();
                if (machine == null || !machine.acceptsFabricatedContainers()) {
                    return false;
                }
            }
            return true;
        } finally {
            this.visiting = false;
        }
    }

    @Override
    public boolean pushPattern(final ICraftingPatternDetails patternDetails, final InventoryCrafting table,
            final GenericStack[] extraInputs, final EnumFacing ejectionDirection) {
        if (this.isOutput() || !this.getProxy().isActive() || this.visiting) {
            return false;
        }

        this.visiting = true;
        try {
            final List<PartP2PInterface> outputs = this.getOutputList();
            final int count = outputs.size();

            final BlockingMode blocking = this.sourceBlockingMode();
            final long now = this.getTile().getWorld().getTotalWorldTime();

            for (int i = 0; i < count; i++) {
                final int index = Math.floorMod(this.nextOutput + i, count);
                final PartP2PInterface output = outputs.get(index);
                if (output.refusedThisTick(patternDetails, now)) {
                    continue;
                }
                if (output.accept(patternDetails, table, extraInputs, blocking)) {
                    // Start at the next one, so a second pattern in the same tick goes to a second machine.
                    this.nextOutput = Math.floorMod(index + 1, count);
                    return true;
                }
                output.markRefused(patternDetails, now);
            }
            return false;
        } finally {
            this.visiting = false;
        }
    }

    /**
     * How hard the interface being served refuses a busy machine. It is the interface's setting rather than
     * the tunnel's, but it is applied per output: a machine that still holds something is skipped and the
     * next one tried, which is the whole point of driving many machines from one interface. Smart blocking
     * is judged per output for that same reason - the machine running this recipe is the one that may have
     * another helping of it, and its neighbours may not.
     */
    private BlockingMode sourceBlockingMode() {
        final DualityInterface duality = this.getServedInterface();
        return duality == null ? BlockingMode.NO : duality.getBlockingMode();
    }

    /**
     * The interface this tunnel's input stands in front of, whichever side of the tunnel this is. Down a
     * chain the input faces the previous tunnel's output rather than the interface itself, so the walk
     * carries on from there; the depth is capped rather than tracked, since a ring has no interface to find
     * however far it is followed.
     */
    @Nullable
    private DualityInterface getServedInterface() {
        return this.getServedInterface(MAX_CHAIN);
    }

    @Nullable
    private DualityInterface getServedInterface(final int remainingHops) {
        if (remainingHops <= 0) {
            return null;
        }

        final PartP2PInterface input = this.isOutput() ? this.getInputTunnel() : this;
        if (input == null) {
            return null;
        }

        final TileEntity te = input.getFacingTile();
        final EnumFacing facing = input.getFacingSide();

        if (te instanceof IInterfaceHost) {
            return ((IInterfaceHost) te).getInterfaceDuality();
        }
        if (te instanceof IPartHost) {
            final IPart part = ((IPartHost) te).getPart(facing);
            if (part instanceof IInterfaceHost) {
                return ((IInterfaceHost) part).getInterfaceDuality();
            }
            if (part instanceof PartP2PInterface) {
                return ((PartP2PInterface) part).getServedInterface(remainingHops - 1);
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ the machine's side

    /**
     * Takes a pattern the interface has already laid out and hands it to the machine in front, all or
     * nothing. A machine that speaks {@link ICraftingMachine} - including another tunnel's input - is given
     * the table directly; anything else is loaded through the send queue, which carries items only, and
     * has its fluids poured straight in.
     */
    private boolean accept(final ICraftingPatternDetails patternDetails, final InventoryCrafting table,
            final GenericStack[] extraInputs, final BlockingMode blocking) {
        if (!this.isOutput() || !this.getProxy().isActive() || this.hasItemsToSend()) {
            return false;
        }

        final TileEntity te = this.getFacingTile();
        if (te == null) {
            return false;
        }

        final EnumFacing facing = this.getFacingSide();
        final ICraftingMachine machine = ICraftingMachine.of(te, facing);
        if (machine != null && machine.acceptsPlans()) {
            return machine.pushPattern(patternDetails, table, extraInputs, facing);
        }
        // The non-item inputs go straight into the machine the way the interface fills a neighbour of its own;
        // a pattern of fluids alone needs no slots at all.
        final TileEntity self = this.getTile();
        final EnumFacing toMachine = this.getSide().getFacing();
        final boolean hasItems = !table.isEmpty();

        final InventoryAdaptor ad = InventoryAdaptor.getAdaptor(te, facing);
        if (ad == null && hasItems) {
            return false;
        }

        if (blocking != BlockingMode.NO && !(blocking == BlockingMode.SMART && this.ranLast(patternDetails))
                && ((ad != null && DualityInterface.invIsBlocked(ad, te, facing))
                        || DualityInterface.holdsAnyOf(self, toMachine, DualityInterface.typesOf(extraInputs)))) {
            return false;
        }

        if ((hasItems && !DualityInterface.acceptsItems(ad, table))
                || !DualityInterface.acceptsExtras(self, toMachine, extraInputs)) {
            return false;
        }

        for (int x = 0; x < table.getSizeInventory(); x++) {
            final ItemStack is = table.getStackInSlot(x);
            if (!is.isEmpty()) {
                this.waitingToSend.add(is.copy());
            }
        }
        this.pendingExtras.addAll(DualityInterface.pushExtras(self, toMachine, extraInputs));

        this.lastRan = patternDetails;
        this.pushItemsOut();
        if (this.hasItemsToSend()) {
            this.markForSaving();
            try {
                this.getProxy().getTick().wakeDevice(this.getProxy().getNode());
            } catch (final GridAccessException ignored) {
            }
        }
        return true;
    }

    private boolean refusedThisTick(final ICraftingPatternDetails pattern, final long now) {
        if (this.refusedTick != now) {
            return false;
        }
        for (final ICraftingPatternDetails p : this.refused) {
            if (p == pattern) {
                return true;
            }
        }
        return false;
    }

    private void markRefused(final ICraftingPatternDetails pattern, final long now) {
        if (this.refusedTick != now) {
            this.refusedTick = now;
            this.refused.clear();
        }
        this.refused.add(pattern);
    }

    /** As {@code DualityInterface.ranLastOnFace}: hash as the gate, comparison as the answer. */
    private boolean ranLast(final ICraftingPatternDetails pattern) {
        return this.lastRan != null && this.lastRan.hashCode() == pattern.hashCode()
                && this.lastRan.equals(pattern);
    }

    public boolean hasItemsToSend() {
        return !this.waitingToSend.isEmpty() || !this.pendingExtras.isEmpty();
    }

    /**
     * Drains the queue into the machine in front. Mirrors {@code DualityInterface.pushItemsOut} minus the
     * neighbouring-network case: a tunnel is never pointed at another network's interface, because such an
     * interface answers as a machine and is fed the table whole.
     *
     * @return whether anything left the queue
     */
    private boolean pushItemsOut() {
        boolean moved = this.pendingExtras.push(this.getTile(), this.getSide().getFacing());
        if (this.waitingToSend.isEmpty()) {
            return moved;
        }

        final TileEntity te = this.getFacingTile();
        if (te == null) {
            return moved;
        }

        final InventoryAdaptor ad = InventoryAdaptor.getAdaptor(te, this.getFacingSide());
        if (ad == null) {
            return moved;
        }

        final Iterator<ItemStack> i = this.waitingToSend.iterator();
        while (i.hasNext()) {
            final ItemStack whatToSend = i.next();
            final int waiting = whatToSend.getCount();
            final ItemStack result = ad.addItems(whatToSend);
            moved |= result.getCount() != waiting;

            if (result.isEmpty()) {
                i.remove();
            } else {
                whatToSend.setCount(result.getCount());
                whatToSend.setTagCompound(result.getTagCompound());
            }
        }
        return moved;
    }

    /** The queue changes with every pattern, so only the chunk is marked; the blocks around need not hear of it. */
    private void markForSaving() {
        final TileEntity te = this.getTile();
        te.getWorld().markChunkDirty(te.getPos(), te);
    }

    /** Whether nothing more can be pushed at the moment - what the served interface reports as being busy. */
    public boolean isBlocked(final boolean blocking) {
        if (this.isOutput() || this.visiting) {
            return true;
        }

        this.visiting = true;
        try {
            for (final PartP2PInterface output : this.getOutputList()) {
                if (output.acceptsMore(blocking)) {
                    return false;
                }
            }
            return true;
        } finally {
            this.visiting = false;
        }
    }

    private boolean acceptsMore(final boolean blocking) {
        if (this.hasItemsToSend() || !this.getProxy().isActive()) {
            return false;
        }

        final TileEntity te = this.getFacingTile();
        if (te == null) {
            return false;
        }

        final EnumFacing facing = this.getFacingSide();
        final ICraftingMachine machine = ICraftingMachine.of(te, facing);
        if (machine instanceof PartP2PInterface) {
            return !((PartP2PInterface) machine).isBlocked(blocking);
        }
        if (machine != null) {
            return machine.acceptsPlans();
        }

        final InventoryAdaptor ad = InventoryAdaptor.getAdaptor(te, facing);
        if (ad == null) {
            // A tank or a mana pool: accept() fills it with a pattern of fluids alone.
            final DualityInterface served = this.getServedInterface();
            return served != null && served.freeForOtherTypes(this.getTile(), this.getSide().getFacing());
        }
        return !(blocking && DualityInterface.invIsBlocked(ad, te, facing));
    }

    /**
     * What a terminal should show for the interface behind this tunnel. One kind of machine on every output
     * reads as that machine standing next to the interface, which is what the player built; a mixture can
     * only be named by the tunnel itself.
     */
    public MachineIdentity getRemoteMachineIdentity() {
        if (this.isOutput() || this.visiting) {
            return MachineIdentity.NOTHING;
        }

        this.visiting = true;
        try {
            MachineIdentity found = MachineIdentity.NOTHING;
            int machines = 0;

            for (final PartP2PInterface output : this.getOutputList()) {
                final MachineIdentity identity = output.getFacingMachineIdentity();
                if (identity == MachineIdentity.NOTHING) {
                    continue;
                }

                machines++;
                if (found == MachineIdentity.NOTHING) {
                    found = identity;
                } else if (!found.getName().equals(identity.getName())) {
                    // No ".name" here: a terminal appends it and falls back to the bare key if that misses.
                    final ItemStack self = this.getItemStack();
                    return new MachineIdentity(self.getItem().getTranslationKey(self), self);
                }
            }

            return machines == 0 ? MachineIdentity.NOTHING : found;
        } finally {
            this.visiting = false;
        }
    }

    private MachineIdentity getFacingMachineIdentity() {
        final TileEntity te = this.getFacingTile();
        if (te == null) {
            return MachineIdentity.NOTHING;
        }

        final ICraftingMachine machine = ICraftingMachine.of(te, this.getFacingSide());
        if (machine instanceof PartP2PInterface) {
            return ((PartP2PInterface) machine).getRemoteMachineIdentity();
        }

        return DualityInterface.identifyMachine(this.getTile().getWorld(), this.getTile().getPos(),
                this.getSide().getFacing());
    }

    // ------------------------------------------------------------------ plumbing

    @Nullable
    private ICraftingMachine getFacingMachine() {
        final TileEntity te = this.getFacingTile();
        return te == null ? null : ICraftingMachine.of(te, this.getFacingSide());
    }

    /**
     * The neighbour this tunnel faces, looked up once a tick: a crafting CPU asks for it on every pattern it pushes and
     * on every plan check, and a big craft through tunnels spent a twentieth of its time finding the same tile again.
     */
    @Nullable
    private TileEntity getFacingTile() {
        final TileEntity host = this.getTile();
        if (host == null || host.getWorld() == null) {
            return null;
        }
        final World world = host.getWorld();
        final long now = world.getTotalWorldTime();
        final TileEntity known = this.facingTile;
        if (this.facingTick == now && (known == null || !known.isInvalid())) {
            return known;
        }
        final BlockPos facing = host.getPos().offset(this.getSide().getFacing());
        final TileEntity found = world.isBlockLoaded(facing) ? world.getTileEntity(facing) : null;
        this.facingTile = found;
        this.facingTick = now;
        return found;
    }

    private TileEntity facingTile;
    private long facingTick = Long.MIN_VALUE;

    /** The side of the neighbour that faces this tunnel. */
    private EnumFacing getFacingSide() {
        return this.getSide().getFacing().getOpposite();
    }

    private List<PartP2PInterface> getOutputList() {
        final List<PartP2PInterface> outputs = new ArrayList<>();
        try {
            for (final PartP2PInterface output : this.getOutputs()) {
                outputs.add(output);
            }
        } catch (final GridAccessException ignored) {
        }
        return outputs;
    }

    @Nullable
    private PartP2PInterface getInputTunnel() {
        try {
            for (final PartP2PInterface input : this.getInputs()) {
                return input;
            }
        } catch (final GridAccessException ignored) {
        }
        return null;
    }

    @Override
    public TickingRequest getTickingRequest(final IGridNode node) {
        return new TickingRequest(TickRates.ItemTunnel.getMin(), TickRates.ItemTunnel.getMax(), false, false);
    }

    @Override
    public TickRateModulation tickingRequest(final IGridNode node, final int ticksSinceLastCall) {
        if (!this.hasItemsToSend()) {
            return TickRateModulation.SLEEP;
        }

        if (this.pushItemsOut()) {
            this.markForSaving();
        }
        return this.hasItemsToSend() ? TickRateModulation.SLOWER : TickRateModulation.URGENT;
    }

    @Override
    public void onTunnelNetworkChange() {
        super.onTunnelNetworkChange();
        this.getHost().notifyNeighbors();
    }

    @Override
    public void onTunnelConfigChange() {
        super.onTunnelConfigChange();
        this.getHost().notifyNeighbors();
    }

    /**
     * Only an output hands the served interface's stock to its neighbour, and it is the interface's own
     * item and fluid view rather than network access - a storage bus on an output would otherwise see the
     * whole network without paying for a channel, which is what the ME tunnel is for. An input offers
     * nothing, so the interface never meets its own inventory on the face it pushes into.
     */
    @Override
    public boolean hasCapability(final Capability<?> capabilityClass) {
        // Answered by actually finding the interface rather than by the capability alone: a hopper told
        // there is a handler and then handed null crashes inside Forge's own hook, and an output whose
        // input has been moved off its interface has nothing to offer.
        if (this.getServedStock(capabilityClass) != null) {
            return true;
        }
        return super.hasCapability(capabilityClass);
    }

    @Override
    public <T> T getCapability(final Capability<T> capabilityClass) {
        final T stock = this.getServedStock(capabilityClass);
        if (stock != null) {
            return stock;
        }
        return super.getCapability(capabilityClass);
    }

    @Nullable
    private <T> T getServedStock(final Capability<T> capabilityClass) {
        if (!this.isOutput()
                || (capabilityClass != CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                        && capabilityClass != CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)) {
            return null;
        }

        final DualityInterface duality = this.getServedInterface();
        return duality == null ? null : duality.getCapability(capabilityClass, this.getFacingSide());
    }

    @Override
    public void readFromNBT(final NBTTagCompound data) {
        super.readFromNBT(data);

        this.nextOutput = data.getInteger("nextOutput");
        this.waitingToSend.clear();

        final NBTTagList waiting = data.getTagList("waitingToSend", Constants.NBT.TAG_COMPOUND);
        for (int x = 0; x < waiting.tagCount(); x++) {
            final ItemStack is = ItemStackHelper.stackFromNBT(waiting.getCompoundTagAt(x));
            if (!is.isEmpty()) {
                this.waitingToSend.add(is);
            }
        }
        this.pendingExtras.readFromNBT(data, "waitingExtras");
    }

    @Override
    public void writeToNBT(final NBTTagCompound data) {
        super.writeToNBT(data);

        data.setInteger("nextOutput", this.nextOutput);

        final NBTTagList waiting = new NBTTagList();
        for (final ItemStack is : this.waitingToSend) {
            waiting.appendTag(ItemStackHelper.stackToNBT(is));
        }
        data.setTag("waitingToSend", waiting);
        this.pendingExtras.writeToNBT(data, "waitingExtras");
    }

    @Override
    public void getDrops(final List<ItemStack> drops, final boolean wrenched) {
        super.getDrops(drops, wrenched);
        drops.addAll(this.waitingToSend);
    }
}
