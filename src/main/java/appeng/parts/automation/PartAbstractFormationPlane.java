package appeng.parts.automation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.google.common.collect.ImmutableSet;

import it.unimi.dsi.fastutil.objects.Object2LongMap;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import appeng.api.behaviors.PlacementStrategy;
import appeng.api.behaviors.StackWorldBehaviors;
import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.config.IncludeExclude;
import appeng.api.config.PlaneMode;
import appeng.api.config.RedstoneMode;
import appeng.api.config.Settings;
import appeng.api.upgrades.CardTraits;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.YesNo;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartCollisionHelper;
import appeng.api.parts.IPartHost;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.IStorageSink;
import appeng.api.storage.MEStorage;
import appeng.api.util.AECableType;
import appeng.api.util.KeyTypeSelection;
import appeng.api.util.KeyTypeSelectionHost;
import appeng.api.util.AEPartLocation;
import appeng.api.util.IConfigManager;
import appeng.core.AELog;
import appeng.core.settings.TickRates;
import appeng.core.worlddata.WorldData;
import appeng.helpers.ICraftPriorityTarget;
import appeng.helpers.IPriorityHost;
import appeng.helpers.MultiCraftingTracker;
import appeng.me.GridAccessException;
import appeng.me.helpers.MachineSource;
import appeng.tile.inventory.AppEngInternalAEInventory;
import appeng.util.Platform;
import appeng.util.prioritylist.IPartitionList;

/**
 * Shared base of the formation planes. Replaces the old generic
 * {@code PartAbstractFormationPlane<T extends IAEStack<T>>}, which modelled the plane as an
 * {@code IMEInventory<T>} for exactly one storage channel.
 * <p>
 * A plane no longer serves one key type. {@link MEStorage} is type-erased, the filter holds
 * {@link appeng.api.stacks.GenericStack}s, and {@link PlacementStrategyFacade} routes each key to the
 * {@link PlacementStrategy} registered for <em>its</em> {@link AEKeyType} - so a plane places whatever
 * the world can receive, and a key type an addon registers works here with no change. This base used to
 * carry an abstract {@code getKeyType()} that {@link #insert} rejected everything else against, which
 * put per-type behaviour on the part instead of on the key type.
 */
public abstract class PartAbstractFormationPlane extends PartUpgradeable
        implements IStorageProvider, IPriorityHost, MEStorage, IStorageSink, KeyTypeSelectionHost,
        IGridTickable, ICraftingRequester, ICraftPriorityTarget {

    private boolean wasActive = false;
    private int priority = 0;
    protected boolean blocked = false;

    @Nullable
    private PlacementStrategy placementStrategy;
    private IncludeExclude filterMode = IncludeExclude.WHITELIST;
    @Nullable
    private IPartitionList filter;
    private final KeyTypeSelection keyTypeSelection;
    private final IActionSource source = new MachineSource(this);
    private final MultiCraftingTracker craftingTracker = new MultiCraftingTracker(this, 63, this);
    private int craftPriority = 0;

    public PartAbstractFormationPlane(ItemStack is) {
        super(is);

        this.getConfigManager().registerSetting(Settings.PLANE_MODE, PlaneMode.PASSIVE);
        this.getConfigManager().registerSetting(Settings.REDSTONE_CONTROLLED, RedstoneMode.IGNORE);
        this.getConfigManager().registerSetting(Settings.CRAFT_ONLY, YesNo.NO);

        this.keyTypeSelection = new KeyTypeSelection(() -> {
            this.getHost().markForSave();
            // Which strategies exist is decided once and cached, so it has to be rebuilt.
            this.placementStrategy = null;
        }, StackWorldBehaviors.withPlacementStrategy()::contains);
    }

    /**
     * The plane's configured filter. Its slots hold {@link appeng.api.stacks.GenericStack}s, so any
     * {@link AEKeyType}'s keys can be stored there and {@link #updateFilter()} reads them back
     * type-erased.
     * <p/>
     * This used to be true only of the NBT surface: {@code setStackInSlot}/{@code insertItem} built
     * their slot content with {@code GenericStack.fromItemStack}, which can only yield an
     * {@link appeng.api.stacks.AEItemKey}, so a filter populated through the
     * {@link net.minecraftforge.items.IItemHandler} surface - i.e. through the GUI - could only ever
     * hold items. The fluids phase' stage 0 fixed that at the source:
     * {@code AppEngInternalAEInventory.toGenericStack} now unwraps a placeholder stack back into the key
     * it stands for, so a plane's filter accepts any key type from the GUI like every other filter in
     * the mod.
     */
    protected abstract AppEngInternalAEInventory getConfigInventory();

    /**
     * Number of configured slots that actually count towards the filter (the rest exist only to be
     * expanded into with a Capacity Card), mirroring the pre-port {@code slotsToUse} calculation.
     */
    protected int getFilterSlotsInUse() {
        return 18 + this.getInstalledPoints(CardTraits.CAPACITY) * 9;
    }

    @Override
    protected int getUpgradeSlots() {
        return 5;
    }

    @Override
    public void upgradesChanged() {
        this.updateFilter();
    }

    @Override
    public KeyTypeSelection getKeyTypeSelection() {
        return this.keyTypeSelection;
    }

    @Override
    public Purpose getKeyTypeSelectionPurpose() {
        return Purpose.PLACE;
    }

    @Override
    public void updateSetting(final IConfigManager manager, final Enum settingName, final Enum newValue) {
        this.updateFilter();
        this.getHost().markForSave();
        this.remountStorage();
        this.wake();
    }

    @Override
    public RedstoneMode getRSMode() {
        return (RedstoneMode) this.getConfigManager().getSetting(Settings.REDSTONE_CONTROLLED);
    }

    public boolean isActiveMode() {
        return this.getConfigManager().getSetting(Settings.PLANE_MODE) == PlaneMode.ACTIVE;
    }

    /** A plane that reported nothing to do sleeps, so anything widening what it may place must rouse it. */
    protected final void wake() {
        try {
            this.getProxy().getTick().alertDevice(this.getProxy().getNode());
        } catch (final GridAccessException e) {
            // :P
        }
    }

    @Override
    public TickingRequest getTickingRequest(final IGridNode node) {
        return new TickingRequest(TickRates.FormationPlane.getMin(), TickRates.FormationPlane.getMax(), false, true);
    }

    @Override
    public TickRateModulation tickingRequest(final IGridNode node, final int ticksSinceLastCall) {
        if (!this.isActiveMode()) {
            return TickRateModulation.SLEEP;
        }

        // An active plane places for as long as the network has what it is meant to place, so it never leaves the
        // tick queue: a plane put to sleep while the network was down or the redstone said stop waited for a wake
        // that nothing sent (the block in front doesn't change while nothing is placed). Idle, it slows down to
        // the slowest rate instead and looks again then; whatever wakes it brings it back to the fastest at once.
        if (this.isSleeping() || !this.getProxy().isActive()) {
            return TickRateModulation.SLOWER;
        }

        return this.placeFromNetwork() ? TickRateModulation.FASTER : TickRateModulation.SLOWER;
    }

    /** The slots are read as a list of what to fetch, not as a filter, so an inverter card means nothing here. */
    private boolean placeFromNetwork() {
        if (this.blocked) {
            // The flag follows neighbour updates, and a block taken away without one (some mods' machines set the
            // block quietly) left the plane blocked in front of an empty space. The world says how it really is.
            this.refreshBlocked();
            if (this.blocked) {
                return false;
            }
        }

        final MEStorage storage;
        final IEnergySource energy;
        final KeyCounter network;
        final ICraftingGrid crafting;
        try {
            storage = this.getProxy().getStorage().getInventory();
            network = this.getProxy().getStorage().getCachedInventory();
            energy = this.getProxy().getEnergy();
            crafting = this.getProxy().getCrafting();
        } catch (final GridAccessException e) {
            return false;
        }

        final AppEngInternalAEInventory config = this.getConfigInventory();
        final int slotsToUse = this.getFilterSlotsInUse();

        for (int x = 0; x < config.getSlots() && x < slotsToUse; x++) {
            final GenericStack request = config.getAEStackInSlot(x);
            if (request == null) {
                continue;
            }

            if (this.craftOnly()) {
                if (this.orderCraft(crafting, x, request.what())) {
                    return true;
                }
                continue;
            }

            if (this.isInstalled(CardTraits.FUZZY)) {
                final FuzzyMode fzMode = (FuzzyMode) this.getConfigManager().getSetting(Settings.FUZZY_MODE);
                for (final Object2LongMap.Entry<AEKey> match : new ArrayList<>(network.findFuzzy(request.what(), fzMode))) {
                    if (this.place(storage, energy, match.getKey())) {
                        return true;
                    }
                }
            } else if (network.get(request.what()) > 0) {
                // Asked before the world, since place() simulates through the item's own placement logic. The
                // fuzzy branch above never needed the check: it walks what the network holds.
                if (this.place(storage, energy, request.what())) {
                    return true;
                }
            } else if (this.isCraftingEnabled() && this.orderCraft(crafting, x, request.what())) {
                return true;
            }
        }

        return false;
    }

    /** Asks the world first, so a blocked plane does not take a stack out of the network and put it back. */
    private boolean place(final MEStorage storage, final IEnergySource energy, final AEKey what) {
        final long wanted = this.placementAmount(what);
        if (this.placeInWorld(what, wanted, Actionable.SIMULATE) <= 0) {
            return false;
        }

        final long taken = Platform.poweredExtraction(energy, storage, what, wanted, this.source, Actionable.MODULATE);
        if (taken <= 0) {
            return false;
        }

        final long placed = this.placeInWorld(what, taken, Actionable.MODULATE);
        if (placed < taken) {
            final long back = storage.insert(what, taken - placed, Actionable.MODULATE, this.source);
            if (back < taken - placed && what instanceof AEItemKey itemKey) {
                final TileEntity te = this.getHost().getTile();
                Platform.spawnDrops(te.getWorld(), te.getPos(),
                        Collections.singletonList(itemKey.toStack((int) Math.min(Integer.MAX_VALUE, taken - placed - back))));
            }
        }

        return placed > 0;
    }

    /**
     * Orders exactly one placement's worth. Asking for more would leave the rest with the cpu: a plane that
     * has just put a block down is blocked until somebody takes it away, and the job would never close.
     * <p>
     * Whether the world can take it is answered from {@link #blocked} rather than by simulating the
     * placement: a simulation hands the item to the world's fake player, which is audible for anything that
     * makes a noise being placed, and this runs on every tick the network holds none of what the plane is
     * meant to place. The flag says the same thing and costs nothing, and is kept up to date by whatever
     * changes the block in front.
     */
    private boolean orderCraft(final ICraftingGrid cg, final int slot, final AEKey what) {
        final long amount = this.placementAmount(what);

        try {
            final boolean ordered = this.craftingTracker.handleCrafting(slot, amount, what, () -> !this.blocked,
                    this.getTile().getWorld(), this.getProxy().getGrid(), cg, this.source);
            if (ordered) {
                this.getHost().markForSave();
            }
            return ordered;
        } catch (final GridAccessException e) {
            return false;
        }
    }

    private boolean craftOnly() {
        return this.isCraftingEnabled() && this.getConfigManager().getSetting(Settings.CRAFT_ONLY) == YesNo.YES;
    }

    private boolean isCraftingEnabled() {
        return this.isInstalled(CardTraits.CRAFTING);
    }

    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        return this.craftingTracker.getRequestedJobs();
    }

    @Override
    public void jobStateChange(final ICraftingLink link) {
        this.craftingTracker.jobStateChange(link);
        this.getHost().markForSave();
    }

    /**
     * The result goes straight into the world rather than through {@link #insert}: an active plane is not
     * mounted as storage, and this is a delivery to it rather than something the network is pushing at it.
     */
    @Override
    public GenericStack injectCraftedItems(final ICraftingLink link, final GenericStack items, final Actionable mode) {
        // A cpu that cannot hand its result over tries again on every tick, so a blocked plane would run the
        // item's own placement logic that often for as long as the block in front stands there.
        if (this.blocked) {
            return items;
        }

        try {
            if (this.getProxy().isActive()) {
                final IEnergyGrid energy = this.getProxy().getEnergy();
                // What moving it costs anywhere else: per operation, which is a bucket of a fluid.
                final double power = (double) items.amount() / Math.max(1, items.what().getAmountPerOperation());

                if (energy.extractAEPower(power, mode, PowerMultiplier.CONFIG) > power - 0.01) {
                    final long placed = this.placeInWorld(items.what(), items.amount(), mode);
                    final long remaining = items.amount() - placed;

                    if (remaining <= 0) {
                        return null;
                    }
                    return new GenericStack(items.what(), remaining);
                }
            }
        } catch (final GridAccessException e) {
            AELog.debug(e);
        }

        return items;
    }

    @Override
    public int getCraftPriority() {
        return this.craftPriority;
    }

    @Override
    public void setCraftPriority(final int priority) {
        this.craftPriority = priority;
        this.getHost().markForSave();
    }

    /** How much of one key to take per operation: one unit - a block, a bucket - unless a subclass says more. */
    protected long placementAmount(final AEKey what) {
        return what.getAmountPerUnit();
    }

    /** Places without consulting the filter: both paths into this have already asked it. */
    protected abstract long placeInWorld(AEKey what, long amount, Actionable mode);

    protected final void updateFilter() {
        var builder = IPartitionList.builder();
        if (this.isInstalled(CardTraits.FUZZY)) {
            builder.fuzzyMode((FuzzyMode) this.getConfigManager().getSetting(Settings.FUZZY_MODE));
        }
        var config = getConfigInventory();
        int slotsToUse = getFilterSlotsInUse();
        for (int x = 0; x < config.getSlots() && x < slotsToUse; x++) {
            var stack = config.getAEStackInSlot(x);
            if (stack != null) {
                builder.add(stack.what());
            }
        }
        this.filter = builder.build();
        this.filterMode = this.isInstalled(CardTraits.INVERTER) ? IncludeExclude.BLACKLIST
                : IncludeExclude.WHITELIST;
    }

    protected final void remountStorage() {
        IStorageProvider.requestUpdate(this.getProxy().getNode());
    }

    public void stateChanged() {
        final boolean currentActive = this.getProxy().isActive();
        if (this.wasActive != currentActive) {
            this.wasActive = currentActive;
            this.remountStorage();
            this.getHost().markForUpdate();
            // An active plane idled at its slowest rate while the network was down (channels being handed out
            // again, power gone); it goes back to the fastest as soon as the network is back.
            if (currentActive) {
                this.wake();
            }
        }
    }

    @Override
    public void getBoxes(final IPartCollisionHelper bch) {
        int minX = 1;
        int minY = 1;
        int maxX = 15;
        int maxY = 15;

        final IPartHost host = this.getHost();
        if (host != null) {
            final TileEntity te = host.getTile();
            final BlockPos pos = te.getPos();
            final EnumFacing e = bch.getWorldX();
            final EnumFacing u = bch.getWorldY();

            if (this.isTransitionPlane(te.getWorld().getTileEntity(pos.offset(e.getOpposite())), this.getSide())) {
                minX = 0;
            }
            if (this.isTransitionPlane(te.getWorld().getTileEntity(pos.offset(e)), this.getSide())) {
                maxX = 16;
            }
            if (this.isTransitionPlane(te.getWorld().getTileEntity(pos.offset(u.getOpposite())), this.getSide())) {
                minY = 0;
            }
            if (this.isTransitionPlane(te.getWorld().getTileEntity(pos.offset(u)), this.getSide())) {
                maxY = 16;
            }
        }

        bch.addBox(5, 5, 14, 11, 11, 15);
        bch.addBox(minX, minY, 15, maxX, maxY, 16);
    }

    public PlaneConnections getConnections() {
        final EnumFacing facingRight, facingUp;
        AEPartLocation location = this.getSide();
        switch (location) {
            case UP:
                facingRight = EnumFacing.EAST;
                facingUp = EnumFacing.NORTH;
                break;
            case DOWN:
                facingRight = EnumFacing.WEST;
                facingUp = EnumFacing.NORTH;
                break;
            case NORTH:
                facingRight = EnumFacing.WEST;
                facingUp = EnumFacing.UP;
                break;
            case SOUTH:
                facingRight = EnumFacing.EAST;
                facingUp = EnumFacing.UP;
                break;
            case WEST:
                facingRight = EnumFacing.SOUTH;
                facingUp = EnumFacing.UP;
                break;
            case EAST:
                facingRight = EnumFacing.NORTH;
                facingUp = EnumFacing.UP;
                break;
            default:
            case INTERNAL:
                return PlaneConnections.of(false, false, false, false);
        }

        boolean left = false, right = false, down = false, up = false;

        final IPartHost host = this.getHost();
        if (host != null) {
            final TileEntity te = host.getTile();
            final BlockPos pos = te.getPos();

            if (this.isTransitionPlane(te.getWorld().getTileEntity(pos.offset(facingRight.getOpposite())), this.getSide())) {
                left = true;
            }
            if (this.isTransitionPlane(te.getWorld().getTileEntity(pos.offset(facingRight)), this.getSide())) {
                right = true;
            }
            if (this.isTransitionPlane(te.getWorld().getTileEntity(pos.offset(facingUp.getOpposite())), this.getSide())) {
                down = true;
            }
            if (this.isTransitionPlane(te.getWorld().getTileEntity(pos.offset(facingUp)), this.getSide())) {
                up = true;
            }
        }

        return PlaneConnections.of(up, right, down, left);
    }

    /** Whether the block in front leaves room, read from the world, for the plane and its placement strategies. */
    private void refreshBlocked() {
        final TileEntity te = this.getHost().getTile();
        final World w = te.getWorld();
        final BlockPos tePos = te.getPos().offset(this.getSide().getFacing());

        this.blocked = !w.isBlockLoaded(tePos) || !w.getBlockState(tePos).getBlock().isReplaceable(w, tePos);
        if (this.placementStrategy != null) {
            this.placementStrategy.clearBlocked();
        }
    }

    @Override
    public void onNeighborChanged(IBlockAccess w, BlockPos pos, BlockPos neighbor) {
        // With a redstone card the plane idles while the signal says so; a change of the signal comes from any
        // side, and the wake has it look at once rather than at its slow idle rate.
        if (this.isInstalled(CardTraits.REDSTONE)) {
            this.wake();
        }
        if (pos.offset(this.getSide().getFacing()).equals(neighbor)) {
            this.refreshBlocked();
            if (!this.blocked) {
                this.wake();
            }
        }
    }

    @Override
    public float getCableConnectionLength(AECableType cable) {
        return 1;
    }

    protected boolean isTransitionPlane(final TileEntity blockTileEntity, final AEPartLocation side) {
        if (blockTileEntity instanceof IPartHost) {
            final IPart p = ((IPartHost) blockTileEntity).getPart(side);
            return p != null && this.getClass() == p.getClass();
        }
        return false;
    }

    /**
     * Lazily built once the node exists; cleared whenever the plane leaves/rejoins a grid (a new grid
     * means a potentially different owning player).
     */
    protected final PlacementStrategy getPlacementStrategies() {
        if (this.placementStrategy == null) {
            var node = this.getProxy().getNode();
            if (node == null) {
                return PlacementStrategy.noop();
            }

            final TileEntity self = this.getHost().getTile();
            final BlockPos fromPos = self.getPos().offset(this.getSide().getFacing());
            final EnumFacing fromSide = this.getSide().getFacing().getOpposite();
            final UUID owner = resolveOwnerUuid(node.getPlayerID());

            Map<AEKeyType, PlacementStrategy> strategies = StackWorldBehaviors.createPlacementStrategies(
                    self.getWorld(), fromPos, fromSide, self, owner);
            strategies.keySet().removeIf(this.keyTypeSelection.enabledPredicate().negate());
            this.placementStrategy = new PlacementStrategyFacade(strategies);
        }
        return this.placementStrategy;
    }

    /** From the world's player list, so the owner need not be online: an absent owner left the plane anonymous. */
    @Nullable
    private UUID resolveOwnerUuid(int playerId) {
        return playerId < 0 ? null : WorldData.instance().playerData().getPlayerUUID(playerId);
    }

    // --- MEStorage: only insert() is meaningfully implemented, matching the pre-port
    // IMEInventory<T>#extractItems()/getAvailableItems() no-ops. insert() itself stays abstract here
    // (like the pre-port left injectItems() abstract) because it needs the concrete subclass' own
    // settings (e.g. Settings.PLACE_BLOCK only makes sense for item-shaped keys).

    @Override
    public abstract long insert(AEKey what, long amount, Actionable mode, IActionSource source);

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        return 0;
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        // The plane doesn't stock anything of its own -- nothing to report. What it accepts goes into the
        // world, which is why it is an IStorageSink: the network must not count it as stored here.
    }

    @Override
    public ITextComponent getDescription() {
        return new TextComponentString(this.getItemStackRepresentation().getDisplayName());
    }

    /**
     * @return true if the key is accepted by the plane's own filter/whitelist configuration (not
     *         whether the world can actually receive it -- that's for the placement strategy to say).
     */
    protected boolean matchesConfiguredFilter(AEKey what) {
        return this.filter == null || this.filter.matchesFilter(what, this.filterMode);
    }

    @Override
    public void readFromNBT(final NBTTagCompound data) {
        super.readFromNBT(data);
        this.priority = data.getInteger("priority");
        this.craftPriority = data.getInteger("craftPriority");
        this.craftingTracker.readFromNBT(data);
        this.keyTypeSelection.readFromNBT(data);
    }

    @Override
    public void writeToNBT(final NBTTagCompound data) {
        super.writeToNBT(data);
        data.setInteger("priority", this.getPriority());
        data.setInteger("craftPriority", this.craftPriority);
        this.craftingTracker.writeToNBT(data);
        this.keyTypeSelection.writeToNBT(data);
    }

    @Override
    public int getPriority() {
        return this.priority;
    }

    @Override
    public void setPriority(final int newValue) {
        this.priority = newValue;
        this.getHost().markForSave();
        this.remountStorage();
    }

    @Override
    public void mountInventories(final IStorageMounts mounts) {
        if (this.getProxy().isActive() && !this.isActiveMode()) {
            this.updateFilter();
            mounts.mount(this, this.priority);
        }
    }
}
