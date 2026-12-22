package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

import java.util.Map;
import java.util.List;
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public abstract class SubstanceFlowing extends BaseFlowingFluid {
    private static final ThreadLocal<LiquidProperties> CURRENT = new ThreadLocal<>();

    protected SubstanceFlowing(Properties properties) {
        super(properties);
    }

    @Override
    public void tick(Level level, BlockPos pos, FluidState state) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (!(server.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity source)
                || source.recovering() || source.cell().empty()) {
            return;
        }
        if (source.settled(server.getGameTime())) {
            LiquidCellIndex.fallSoon(server, pos);
            wake(server, pos);
            return;
        }
        LiquidProperties previous = CURRENT.get();
        CURRENT.set(LiquidProbe.properties(level, pos));
        try {
            NativeLiquidBridge.contact(server, pos);
            BlockPos below = pos.below();
            if (!server.isOutsideBuildHeight(below) && server.hasChunkAt(below)
                    && LiquidGravity.queueSource(server, pos, source)) {
                wake(server, pos);
                return;
            }
            InfiniteWaterSupply.refill(server, pos, source);
            InfiniteWaterSupply.createAdjacent(server, pos);
            if (!Reservoir.exchangeBlock(server, pos, source)) {
                source.levelNetwork(server, this);
            }
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    boolean spreadHorizontally(ServerLevel level, Map<BlockPos, SubstanceLiquidBlockEntity> holders,
                               List<LiquidBatch.Request> requests) {
        var table = ElementTableHolder.get();
        if (table == null) {
            return false;
        }
        var field = ContentField.get(level);
        var initial = new TreeMap<BlockPos, ContentCell>();
        var states = new TreeMap<BlockPos, BlockState>();
        var create = new TreeSet<BlockPos>();
        var previous = CURRENT.get();
        try {
            for (var entry : holders.entrySet()) {
                BlockPos pos = entry.getKey();
                var source = entry.getValue();
                initial.put(pos, source.cell());
                states.put(pos, level.getBlockState(pos));
                CURRENT.set(source.properties());
                collectOutlets(level, field, pos, source.cell(), initial, states, create, requests);
            }
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
        if (requests.isEmpty()) {
            return false;
        }
        BlockPos origin = holders.keySet().iterator().next();
        boolean crossCreation = create.stream().anyMatch(pos -> (pos.getX() >> 4) != (origin.getX() >> 4)
                || (pos.getZ() >> 4) != (origin.getZ() >> 4));
        if (crossCreation && holders.size() + create.size() > LiquidJournal.MAX_MEMBERS) {
            create.removeIf(pos -> {
                if ((pos.getX() >> 4) == (origin.getX() >> 4) && (pos.getZ() >> 4) == (origin.getZ() >> 4)) {
                    return false;
                }
                initial.remove(pos);
                states.remove(pos);
                return true;
            });
            requests.removeIf(request -> !initial.containsKey(request.to()));
        } else if (crossCreation) {
            requests.removeIf(request -> !holders.containsKey(request.to()) && !create.contains(request.to()));
        }
        var updates = LiquidBatch.spread(table, initial, requests);
        var changed = new TreeSet<BlockPos>();
        if (!LiquidTransportCommit.apply(level, field, initial, states, holders, create, updates, changed, false)) {
            for (var entry : holders.entrySet()) {
                var pos = entry.getKey();
                if (level.hasChunkAt(pos) && level.getBlockEntity(pos) == entry.getValue()
                        && !entry.getValue().cell().empty()) {
                    wake(level, pos);
                }
            }
            return false;
        }
        LiquidFieldManager.sync(level, changed);
        return true;
    }

    private void collectOutlets(ServerLevel level, ContentField field, BlockPos pos, ContentCell original,
                                Map<BlockPos, ContentCell> initial, Map<BlockPos, BlockState> states,
                                Set<BlockPos> create, List<LiquidBatch.Request> requests) {
        var layers = LiquidLayers.of(ElementTableHolder.get(), original);
        var sourceFaces = new WettedFaces(layers, List.of());
        Set<Direction> routes = null;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos target = pos.relative(direction);
            if (!level.hasChunkAt(target) || level.isOutsideBuildHeight(target)) {
                continue;
            }
            BlockState state = level.getBlockState(target);
            if (state.getBlock() instanceof SubstanceLiquidBlock || field.transported(level, target)) {
                continue;
            }
            ContentCell targetCell = field.cell(target);
            boolean freeField = ContentCapacity.free(state);
            boolean newAir = false;
            if (freeField && targetCell.empty()) {
                if (original.volume() <= LiquidVolume.FULL / LiquidVolume.LEVELS
                        || !state.getFluidState().isEmpty()) {
                    continue;
                }
                if (routes == null) {
                    routes = routes(level, pos, states.get(pos));
                }
                if (!routes.contains(direction) || !canSpreadTo(level, pos, states.get(pos), direction,
                        target, state, level.getFluidState(target), getFlowing())) {
                    continue;
                }
                newAir = state.isAir() && !field.nativeOwned(target);
            } else if (!freeField && (!state.hasProperty(BlockStateProperties.WATERLOGGED)
                    || state.getValue(BlockStateProperties.WATERLOGGED) && targetCell.empty())) {
                continue;
            }
            if (!LiquidFieldTicker.requestHorizontal(level, field, pos, target, sourceFaces, direction, requests)) {
                continue;
            }
            initial.put(target, targetCell);
            states.put(target, state);
            if (newAir) {
                create.add(target);
            }
        }
    }

    private Set<Direction> routes(ServerLevel level, BlockPos pos, BlockState state) {
        int radius = getSlopeFindDistance(level) + 2;
        for (int x = (pos.getX() - radius) >> 4; x <= (pos.getX() + radius) >> 4; x++) {
            for (int z = (pos.getZ() - radius) >> 4; z <= (pos.getZ() + radius) >> 4; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) {
                    var local = EnumSet.noneOf(Direction.class);
                    for (Direction face : Direction.Plane.HORIZONTAL) {
                        if (level.hasChunkAt(pos.relative(face))) {
                            local.add(face);
                        }
                    }
                    return local;
                }
            }
        }
        return super.getSpread(level, pos, state).keySet();
    }

    private void wake(ServerLevel level, BlockPos pos) {
        level.scheduleTick(pos, level.getFluidState(pos).getType(), getTickDelay(level));
    }

    @Override
    protected int getSlopeFindDistance(LevelReader level) {
        LiquidProperties properties = CURRENT.get();
        if (properties == null) {
            return FluidRules.get().flowDistance();
        }
        return Math.max(1, (int) Math.round(FluidRules.get().flowDistance() * 1000.0
                / Math.max(1000, properties.viscosity())));
    }

    @Override
    protected int getDropOff(LevelReader level) {
        LiquidProperties properties = CURRENT.get();
        if (properties == null) {
            return FluidRules.get().flowDropOff();
        }
        return Math.max(1, (int) Math.round(FluidRules.get().flowDropOff()
                * properties.viscosity() / 1000.0));
    }

    @Override
    public int getTickDelay(LevelReader level) {
        LiquidProperties properties = CURRENT.get();
        if (properties == null) {
            return FluidRules.get().flowRate();
        }
        return Math.max(1, (int) Math.round(FluidRules.get().flowRate()
                * properties.viscosity() / 1000.0));
    }

    public static class Source extends SubstanceFlowing {
        public Source(Properties properties) {
            super(properties);
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }

    public static class Flowing extends SubstanceFlowing {
        public Flowing(Properties properties) {
            super(properties);
            registerDefaultState(getStateDefinition().any().setValue(LEVEL, 7));
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }
}
