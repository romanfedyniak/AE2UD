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

package appeng.tile.crafting;



import appeng.api.AEApi;
import appeng.api.config.*;
import appeng.api.definitions.ITileDefinition;
import appeng.api.implementations.IPowerChannelState;
import appeng.api.implementations.IUpgradeableHost;
import appeng.api.implementations.tiles.ICraftingMachine;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.FabricatedSlots;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.networking.energy.IPowerUsageReporter;
import appeng.api.networking.events.MENetworkEventSubscribe;
import appeng.api.networking.events.MENetworkPowerStatusChange;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.IStorageMonitorableAccessor;
import appeng.api.storage.MEStorage;
import appeng.api.upgrades.CardTrait;
import appeng.api.upgrades.CardTraits;
import appeng.api.util.AECableType;
import appeng.api.util.AEPartLocation;
import appeng.api.util.DimensionalCoord;
import appeng.api.util.IConfigManager;
import appeng.capabilities.Capabilities;
import appeng.container.ContainerNull;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.PacketAssemblerAnimation;
import appeng.items.misc.ItemEncodedPattern;
import appeng.me.GridAccessException;
import appeng.me.helpers.MachineSource;
import appeng.me.helpers.PowerUsageMeter;
import appeng.parts.automation.DefinitionUpgradeInventory;
import appeng.parts.automation.UpgradeInventory;
import appeng.tile.grid.AENetworkInvTile;
import appeng.tile.inventory.AppEngInternalInventory;
import appeng.util.ConfigManager;
import appeng.util.IConfigManagerHost;
import appeng.util.InventoryAdaptor;
import appeng.util.Platform;
import appeng.util.UpgradeSpeedCalculations;
import appeng.util.helpers.ItemHandlerUtil;
import appeng.util.inv.InvOperation;
import appeng.util.inv.WrapperChainedItemHandler;
import appeng.util.inv.WrapperFilteredItemHandler;
import appeng.util.inv.filter.IAEItemFilter;
import io.netty.buffer.ByteBuf;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraftforge.items.IItemHandler;

import java.io.IOException;
import java.util.EnumMap;
import java.util.List;

import static appeng.helpers.ItemStackHelper.stackFromNBT;
import static appeng.helpers.ItemStackHelper.stackWriteToNBT;


public class TileMolecularAssembler extends AENetworkInvTile implements IUpgradeableHost, IConfigManagerHost, IGridTickable, ICraftingMachine, IPowerChannelState,
        IPowerUsageReporter {

    private final PowerUsageMeter powerUsage = new PowerUsageMeter();
    private final InventoryCrafting craftingInv;
    private final AppEngInternalInventory gridInv = new AppEngInternalInventory(this, 9 + 1, 1);
    private final AppEngInternalInventory patternInv = new AppEngInternalInventory(this, 1, 1);
    private final IItemHandler gridInvExt = new WrapperFilteredItemHandler(this.gridInv, new CraftingGridFilter());
    private final IItemHandler internalInv = new WrapperChainedItemHandler(this.gridInv, this.patternInv);
    private final EnumMap<EnumFacing, Neighbor> neighbors = new EnumMap<>(EnumFacing.class);
    private final IConfigManager settings;
    private final UpgradeInventory upgrades;
    private boolean isPowered = false;
    private AEPartLocation pushDirection = AEPartLocation.INTERNAL;
    private ItemStack myPattern = ItemStack.EMPTY;
    private ICraftingPatternDetails myPlan = null;
    private double progress = 0;
    private boolean isAwake = false;
    private boolean forcePlan = false;
    private boolean reboot = true;
    private final IActionSource mySrc = new MachineSource(this);

    public TileMolecularAssembler() {
        final ITileDefinition assembler = AEApi.instance().definitions().blocks().molecularAssembler();

        this.settings = new ConfigManager(this);
        this.settings.registerSetting(Settings.REDSTONE_CONTROLLED, RedstoneMode.IGNORE);
        this.getProxy().setIdlePowerUsage(0.0);
        this.upgrades = new DefinitionUpgradeInventory(assembler, this, this.getUpgradeSlots());
        this.craftingInv = new InventoryCrafting(new ContainerNull(), 3, 3);

    }

    private int getUpgradeSlots() {
        return 5;
    }

    public void updateNeighbors() {
        for (EnumFacing f : EnumFacing.VALUES) {
            // Looking would load the chunk, or generate it.
            if (!world.isBlockLoaded(pos.offset(f))) {
                neighbors.remove(f);
                continue;
            }
            TileEntity te = world.getTileEntity(pos.offset(f));
            Object capability = null;
            if (te != null) {
                // Prioritize a handler to directly link to another ME network
                IStorageMonitorableAccessor accessor = te.getCapability(Capabilities.STORAGE_MONITORABLE_ACCESSOR, f.getOpposite());

                if (accessor != null) {
                    MEStorage inventory = accessor.getInventory(this.mySrc);
                    if (inventory != null) {
                        capability = inventory;
                    }
                }

                if (capability == null) {
                    capability = InventoryAdaptor.getAdaptor(te, f.getOpposite());
                }
            }

            if (capability != null) {
                neighbors.put(f, new Neighbor(te, capability));
            } else {
                neighbors.remove(f);
            }
        }
    }

    @Override
    public void onReady() {
        super.onReady();
        updateNeighbors();
    }

    public void updateNeighbors(IBlockAccess w, BlockPos pos, BlockPos neighbor) {
        EnumFacing updateFromFacing;
        if (pos.getX() != neighbor.getX()) {
            if (pos.getX() > neighbor.getX()) {
                updateFromFacing = EnumFacing.WEST;
            } else {
                updateFromFacing = EnumFacing.EAST;
            }
        } else if (pos.getY() != neighbor.getY()) {
            if (pos.getY() > neighbor.getY()) {
                updateFromFacing = EnumFacing.DOWN;
            } else {
                updateFromFacing = EnumFacing.UP;
            }
        } else if (pos.getZ() != neighbor.getZ()) {
            if (pos.getZ() > neighbor.getZ()) {
                updateFromFacing = EnumFacing.NORTH;
            } else {
                updateFromFacing = EnumFacing.SOUTH;
            }
        } else {
            return;
        }

        if (pos.offset(updateFromFacing).equals(neighbor)) {
            if (w instanceof World world && !world.isBlockLoaded(neighbor)) {
                neighbors.remove(updateFromFacing);
                return;
            }
            TileEntity te = w.getTileEntity(neighbor);
            Object capability = null;
            if (te != null) {
                // Prioritize a handler to directly link to another ME network
                IStorageMonitorableAccessor accessor = te.getCapability(Capabilities.STORAGE_MONITORABLE_ACCESSOR, updateFromFacing.getOpposite());

                if (accessor != null) {
                    MEStorage inventory = accessor.getInventory(this.mySrc);
                    if (inventory != null) {
                        capability = inventory;
                    }
                }

                if (capability == null) {
                    capability = InventoryAdaptor.getAdaptor(te, updateFromFacing.getOpposite());
                }
            }

            if (capability != null) {
                neighbors.put(updateFromFacing, new Neighbor(te, capability));
            } else {
                neighbors.remove(updateFromFacing);
            }
        }
    }

    @Override
    public boolean pushPattern(final ICraftingPatternDetails patternDetails, final InventoryCrafting table,
            final GenericStack[] extraInputs, final EnumFacing where) {
        if (extraInputs.length > 0) {
            return false;
        }
        if (this.myPattern.isEmpty()) {
            boolean isEmpty = ItemHandlerUtil.isEmpty(this.gridInv) && ItemHandlerUtil.isEmpty(this.patternInv);

            if (isEmpty && this.canRun(patternDetails)) {
                this.forcePlan = true;
                this.myPlan = patternDetails;
                this.pushDirection = AEPartLocation.fromFacing(where);

                for (int x = 0; x < table.getSizeInventory(); x++) {
                    this.gridInv.setStackInSlot(x, table.getStackInSlot(x));
                }

                this.updateSleepiness();
                this.saveChanges();
                return true;
            }
        }
        return false;
    }

    private void updateSleepiness() {
        final boolean wasEnabled = this.isAwake;
        this.isAwake = this.canPush() || this.myPlan != null && this.hasMats();
        if (wasEnabled != this.isAwake) {
            try {
                if (this.isAwake) {
                    this.getProxy().getTick().wakeDevice(this.getProxy().getNode());
                } else {
                    this.getProxy().getTick().sleepDevice(this.getProxy().getNode());
                }
            } catch (final GridAccessException e) {
                // :P
            }
        }
    }

    private boolean canPush() {
        return !this.gridInv.getStackInSlot(9).isEmpty();
    }

    private boolean hasMats() {
        if (this.myPlan == null) {
            return false;
        }

        for (int x = 0; x < this.craftingInv.getSizeInventory(); x++) {
            this.craftingInv.setInventorySlotContents(x, this.gridInv.getStackInSlot(x));
            if (!myPlan.isValidItemForSlot(x, craftingInv.getStackInSlot(x), world)) {
                return false;
            }
        }

        return this.myPlan.getOutputs().length > 0;
    }

    @Override
    public boolean acceptsPlans() {
        return ItemHandlerUtil.isEmpty(this.patternInv);
    }

    /**
     * A crafting pattern that fits the grid and takes only items: a bigger bench's pattern belongs in that
     * bench, and one taking essentia or the like belongs in the machine that spends it.
     */
    @Override
    public boolean canRun(final ICraftingPatternDetails patternDetails) {
        if (!patternDetails.isCraftable() || patternDetails.getTableWidth() > 3 || patternDetails.getTableHeight() > 3) {
            return false;
        }
        for (final GenericStack input : patternDetails.getInputs()) {
            if (input != null && !(input.what() instanceof AEItemKey)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean acceptsFabricatedContainers() {
        return true;
    }

    @Override
    public int getInstalledUpgrades(final ItemStack upgradeCard) {
        return this.upgrades.getInstalledUpgrades(upgradeCard);
    }

    @Override
    public int getInstalledPoints(final CardTrait trait) {
        return this.upgrades.getInstalledPoints(trait);
    }

    @Override
    protected boolean readFromStream(final ByteBuf data) throws IOException {
        final boolean c = super.readFromStream(data);
        final boolean oldPower = this.isPowered;
        this.isPowered = data.readBoolean();
        return this.isPowered != oldPower || c;
    }

    @Override
    protected void writeToStream(final ByteBuf data) throws IOException {
        super.writeToStream(data);
        data.writeBoolean(this.isPowered);
    }

    @Override
    public NBTTagCompound writeToNBT(final NBTTagCompound data) {
        super.writeToNBT(data);
        if (this.forcePlan && this.myPlan != null) {
            final ItemStack pattern = this.myPlan.getPattern();
            if (!pattern.isEmpty()) {
                final NBTTagCompound compound = new NBTTagCompound();
                stackWriteToNBT(pattern, compound);
                data.setTag("myPlan", compound);
            }
        }
        // Also with the plan done: what is left of the craft still has to go back where it came from.
        if (this.pushDirection != AEPartLocation.INTERNAL) {
            data.setInteger("pushDirection", this.pushDirection.ordinal());
        }

        this.upgrades.writeToNBT(data, "upgrades");
        this.settings.writeToNBT(data);
        return data;
    }

    @Override
    public void readFromNBT(final NBTTagCompound data) {
        super.readFromNBT(data);
        this.pushDirection = data.hasKey("pushDirection") ? AEPartLocation.fromOrdinal(data.getInteger("pushDirection"))
                : AEPartLocation.INTERNAL;
        if (data.hasKey("myPlan")) {
            final ItemStack myPat = stackFromNBT(data.getCompoundTag("myPlan"));

            if (!myPat.isEmpty() && myPat.getItem() instanceof ItemEncodedPattern) {
                final World w = this.getWorld();
                final ItemEncodedPattern iep = (ItemEncodedPattern) myPat.getItem();
                final ICraftingPatternDetails ph = iep.getPatternForItem(myPat, w);
                if (ph != null && ph.isCraftable()) {
                    this.forcePlan = true;
                    this.myPlan = ph;
                }
            }
        }

        this.upgrades.readFromNBT(data, "upgrades");
        this.settings.readFromNBT(data);
        this.recalculatePlan();
    }

    private void recalculatePlan() {
        this.reboot = true;

        if (this.forcePlan) {
            return;
        }

        final ItemStack is = this.patternInv.getStackInSlot(0);

        if (!is.isEmpty() && is.getItem() instanceof ItemEncodedPattern) {
            if (!ItemStack.areItemStacksEqual(is, this.myPattern)) {
                final World w = this.getWorld();
                final ItemEncodedPattern iep = (ItemEncodedPattern) is.getItem();
                final ICraftingPatternDetails ph = iep.getPatternForItem(is, w);
                final boolean taken = ph != null && ph.isCraftable();

                this.progress = 0;
                this.myPattern = taken ? is : ItemStack.EMPTY;
                this.myPlan = taken ? ph : null;
            }
        } else {
            this.progress = 0;
            this.forcePlan = false;
            this.myPlan = null;
            this.myPattern = ItemStack.EMPTY;
            this.resetPushDirectionWhenEmpty();
        }

        this.updateSleepiness();
    }

    @Override
    public AECableType getCableConnectionType(final AEPartLocation dir) {
        return AECableType.COVERED;
    }

    @Override
    public DimensionalCoord getLocation() {
        return new DimensionalCoord(this);
    }

    @Override
    public IConfigManager getConfigManager() {
        return this.settings;
    }

    @Override
    public IItemHandler getInventoryByName(final String name) {
        if (name.equals("upgrades")) {
            return this.upgrades;
        }

        if (name.equals("mac")) {
            return this.internalInv;
        }

        return null;
    }

    @Override
    public void updateSetting(final IConfigManager manager, final Enum settingName, final Enum newValue) {

    }

    @Override
    public IItemHandler getInternalInventory() {
        return this.internalInv;
    }

    @Override
    protected IItemHandler getItemHandlerForSide(EnumFacing side) {
        return this.gridInvExt;
    }

    @Override
    public void onChangeInventory(final IItemHandler inv, final int slot, final InvOperation mc, final ItemStack removed, final ItemStack added) {
        if (inv == this.gridInv || inv == this.patternInv) {
            this.recalculatePlan();
        }
    }

    public int getCraftingProgress() {
        return (int) this.progress;
    }

    /**
     * Whether that square of the grid holds a container the network conjured for the craft running now.
     * Such a stack is not the machine's to give up - see {@link FabricatedSlots#isConjured}.
     */
    public boolean isConjuredSlot(final int slot) {
        return FabricatedSlots.isConjured(this.myPlan, this.forcePlan, slot);
    }

    @Override
    public void getDrops(final World w, final BlockPos pos, final List<ItemStack> drops) {
        // A container the network assembled out of a fluid is destroyed rather than dropped: it never was
        // an item the network held, and a broken machine would be minting one out of the fluid that paid
        // for it. The craft dies with the machine either way.
        for (int slot = 0; slot < this.gridInv.getSlots(); slot++) {
            if (this.isConjuredSlot(slot)) {
                this.gridInv.setStackInSlot(slot, ItemStack.EMPTY);
            }
        }

        super.getDrops(w, pos, drops);

        for (int h = 0; h < this.upgrades.getSlots(); h++) {
            final ItemStack is = this.upgrades.getStackInSlot(h);
            if (!is.isEmpty()) {
                drops.add(is);
            }
        }
    }

    @Override
    public TickingRequest getTickingRequest(final IGridNode node) {
        this.recalculatePlan();
        this.updateSleepiness();
        return new TickingRequest(1, 1, !this.isAwake, false);
    }

    @Override
    public TickRateModulation tickingRequest(final IGridNode node, int ticksSinceLastCall) {
        if (!this.gridInv.getStackInSlot(9).isEmpty()) {
            this.pushOut(this.gridInv.getStackInSlot(9));

            // did it eject?
            if (this.gridInv.getStackInSlot(9).isEmpty()) {
                this.saveChanges();
            }

            this.ejectHeldItems();
            this.updateSleepiness();
            this.progress = 0;
            return this.isAwake ? TickRateModulation.IDLE : TickRateModulation.SLEEP;
        }

        if (this.myPlan == null) {
            this.updateSleepiness();
            return TickRateModulation.SLEEP;
        }

        if (this.reboot) {
            ticksSinceLastCall = 1;
        }

        if (!this.isAwake) {
            return TickRateModulation.SLEEP;
        }

        this.reboot = false;
        final int speed = UpgradeSpeedCalculations.molecularAssemblerSpeed(
                this.upgrades.getInstalledPoints(CardTraits.SPEED));
        final double wanted = Math.min((double) speed * ticksSinceLastCall, 100 - this.progress);
        this.progress += this.userPower(Math.max(0, wanted), Math.min(speed, 100) / 10.0);

        if (this.progress >= 100) {
            for (int x = 0; x < this.craftingInv.getSizeInventory(); x++) {
                this.craftingInv.setInventorySlotContents(x, this.gridInv.getStackInSlot(x));
            }

            this.progress = 0;
            final ItemStack output = this.myPlan.getOutput(this.craftingInv, this.getWorld());
            if (!output.isEmpty()) {
                // forcePlan is the only honest way to tell an assembled container from a real one, since the
                // two are the same ItemStack: it is set exactly when a crafting CPU pushed this plan, and it
                // is saved to NBT, so it still answers after a reload. Without it, a pattern dropped into an
                // assembler and fed by hand would have the player's own buckets destroyed.
                //
                // Read before pushOut, which clears forcePlan the moment the result is away and may drop
                // myPlan with it. Read after, every craft would look hand-fed and hand back a bucket that
                // was never taken out of the network.
                final ICraftingPatternDetails plan = this.myPlan;
                final boolean cpuSupplied = this.forcePlan;
                final NonNullList<ItemStack> left =
                        Platform.getRemainingItems(plan, this.craftingInv, this.getWorld(), cpuSupplied);

                this.pushOut(output);

                for (int x = 0; x < left.size(); x++) {
                    this.gridInv.setStackInSlot(x, left.get(x));
                }

                if (ItemHandlerUtil.isEmpty(this.patternInv)) {
                    this.forcePlan = false;
                    this.myPlan = null;
                    this.resetPushDirectionWhenEmpty();
                }

                this.ejectHeldItems();

                try {
                    final TargetPoint where = new TargetPoint(this.world.provider.getDimension(), this.pos.getX(), this.pos.getY(), this.pos.getZ(), 32);
                    // NOTE: PacketAssemblerAnimation is appeng.core.sync (wave 4), still on the deleted
                    // IAEItemStack as of this migration. Passing a GenericStack here anticipates the same
                    // IAEItemStack -> GenericStack move already made on TileCraftingMonitorTile#setJob; the
                    // packet class itself must be updated in wave 4 to match, see migration report.
                    final GenericStack item = GenericStack.fromItemStack(output);
                    NetworkHandler.instance().sendToAllAround(new PacketAssemblerAnimation(this.pos, speed, item), where);
                } catch (final IOException e) {
                    // ;P
                }

                this.saveChanges();
                this.updateSleepiness();
                return this.isAwake ? TickRateModulation.IDLE : TickRateModulation.SLEEP;
            }
        }

        return TickRateModulation.FASTER;
    }

    private void ejectHeldItems() {
        if (this.gridInv.getStackInSlot(9).isEmpty()) {
            for (int x = 0; x < 9; x++) {
                final ItemStack is = this.gridInv.getStackInSlot(x);
                if (!is.isEmpty()) {
                    if (this.myPlan == null || !this.myPlan.isValidItemForSlot(x, is, this.world)) {
                        this.gridInv.setStackInSlot(9, is);
                        this.gridInv.setStackInSlot(x, ItemStack.EMPTY);
                        this.saveChanges();
                        return;
                    }
                }
            }
        }
    }

    private double userPower(final double progress, final double acceleratorTax) {
        try {
            final double requestedPower = progress * acceleratorTax;
            final double extracted = this.getProxy().getEnergy()
                    .extractAEPower(requestedPower, Actionable.MODULATE, PowerMultiplier.CONFIG);
            this.powerUsage.record(this.world, extracted, PowerMultiplier.CONFIG);
            // The quotient can fall a hair short of a full payment.
            return extracted >= requestedPower - 0.0001 ? progress : extracted / acceleratorTax;
        } catch (final GridAccessException e) {
            return 0;
        }
    }

    @Override
    public double getActivePowerUsage() {
        return this.powerUsage.average(this.world);
    }

    private void pushOut(ItemStack output) {
        if (this.pushDirection == AEPartLocation.INTERNAL) {
            for (final EnumFacing d : EnumFacing.VALUES) {
                output = this.pushTo(output, d);
                if (output.isEmpty()) {
                    break;
                }
            }
        } else {
            output = this.pushTo(output, this.pushDirection.getFacing());
        }

        if (output.isEmpty() && this.forcePlan) {
            this.forcePlan = false;
            this.recalculatePlan();
        }

        this.gridInv.setStackInSlot(9, output);
        if (!this.forcePlan) {
            this.resetPushDirectionWhenEmpty();
        }
    }

    /**
     * What a CPU-fed craft leaves - the result the interface could not take yet, the containers the recipe hands
     * back - goes back where the craft came from, which is where the CPU waits for it. Only once all of it is out
     * does the assembler push to any side again, as a hand-fed one does.
     */
    private void resetPushDirectionWhenEmpty() {
        if (ItemHandlerUtil.isEmpty(this.gridInv) && ItemHandlerUtil.isEmpty(this.patternInv)) {
            this.pushDirection = AEPartLocation.INTERNAL;
        }
    }

    private ItemStack pushTo(ItemStack output, final EnumFacing d) {
        if (output.isEmpty()) {
            return output;
        }

        // A neighbour whose chunk unloaded sends no update, and inserting into its old tile loses the items.
        final Neighbor cached = neighbors.get(d);
        if (cached != null && !cached.isStill(this.world, this.pos.offset(d))) {
            neighbors.remove(d);
        }

        // An interface tunnel offers its inventory only once it is linked, and linking sends no block update.
        if (!neighbors.containsKey(d)) {
            this.updateNeighbors(this.world, this.pos, this.pos.offset(d));
        }
        final Neighbor neighbor = neighbors.get(d);
        Object capability = neighbor == null ? null : neighbor.handler;
        if (capability instanceof MEStorage) {
            // Prioritize a handler to directly link to another ME network
            MEStorage inv = (MEStorage) capability;
            AEItemKey what = AEItemKey.of(output);
            long originAmt = output.getCount();
            long inserted = inv.insert(what, originAmt, Actionable.MODULATE, this.mySrc);

            if (inserted <= 0) {
                return output;
            } else if (inserted >= originAmt) {
                return ItemStack.EMPTY;
            } else {
                this.saveChanges();
                return what.toStack((int) (originAmt - inserted));
            }
        } else if (capability instanceof InventoryAdaptor) {
            InventoryAdaptor adaptor = (InventoryAdaptor) capability;

            final int size = output.getCount();
            output = adaptor.addItems(output);
            final int newSize = output.isEmpty() ? 0 : output.getCount();

            if (size != newSize) {
                this.saveChanges();
            }
        }

        return output;
    }

    @MENetworkEventSubscribe
    public void onPowerEvent(final MENetworkPowerStatusChange p) {
        this.updatePowerState();
    }

    private void updatePowerState() {
        boolean newState = false;

        try {
            newState = this.getProxy().isActive() && this.getProxy().getEnergy().extractAEPower(1, Actionable.SIMULATE, PowerMultiplier.CONFIG) > 0.0001;
        } catch (final GridAccessException ignored) {

        }

        if (newState != this.isPowered) {
            this.isPowered = newState;
            this.markForUpdate();
        }
    }

    @Override
    public boolean isPowered() {
        return this.isPowered;
    }

    @Override
    public boolean isActive() {
        return this.isPowered;
    }

    /** A side's handler, kept with the tile it came from so it can be told when that tile is gone. */
    private static final class Neighbor {
        private final TileEntity tile;
        private final Object handler;

        private Neighbor(final TileEntity tile, final Object handler) {
            this.tile = tile;
            this.handler = handler;
        }

        private boolean isStill(final World world, final BlockPos at) {
            return !this.tile.isInvalid() && world.isBlockLoaded(at) && world.getTileEntity(at) == this.tile;
        }
    }

    private class CraftingGridFilter implements IAEItemFilter {
        private boolean hasPattern() {
            return TileMolecularAssembler.this.myPlan != null && !ItemHandlerUtil.isEmpty(TileMolecularAssembler.this.patternInv);
        }

        @Override
        public boolean allowExtract(IItemHandler inv, int slot, int amount) {
            return slot == 9;
        }

        @Override
        public boolean allowInsert(IItemHandler inv, int slot, ItemStack stack) {
            if (slot >= 9) {
                return false;
            }

            if (this.hasPattern()) {
                return TileMolecularAssembler.this.myPlan.isValidItemForSlot(slot, stack, TileMolecularAssembler.this.getWorld());
            }
            return false;
        }
    }
}
