package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;

public abstract class SubstanceFlowing extends BaseFlowingFluid {
    private static final ThreadLocal<LiquidProperties> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Flow> FLOW = new ThreadLocal<>();

    private static final class Flow {
        private final SubstanceLiquidBlockEntity source;
        private double horizontal;

        private Flow(SubstanceLiquidBlockEntity source) {
            this.source = source;
        }
    }

    protected SubstanceFlowing(Properties properties) {
        super(properties);
    }

    @Override
    public void tick(Level level, BlockPos pos, FluidState state) {
        CURRENT.set(LiquidProbe.properties(level, pos));
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity source) {
            FLOW.set(new Flow(source));
        }
        try {
            if (level instanceof ServerLevel server && FLOW.get() != null
                    && join(server, pos, FLOW.get().source)) {
                return;
            }
            if (level instanceof ServerLevel server && FLOW.get() != null) {
                for (Direction face : Direction.Plane.HORIZONTAL) {
                    if (!server.hasChunkAt(pos.relative(face))) {
                        wake(server, pos);
                        return;
                    }
                }
            }
            if (!state.isSource()
                    && level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && !holder.cell().empty()) {
                this.spread(level, pos, state);
                return;
            }
            super.tick(level, pos, state);
        } finally {
            CURRENT.remove();
            FLOW.remove();
        }
    }

    private boolean join(ServerLevel level, BlockPos pos, SubstanceLiquidBlockEntity source) {
        double volume = source.cell().volume();
        if (source.cell().empty()) {
            return false;
        }
        BlockPos below = pos.below();
        if (level.getBlockEntity(below) instanceof SubstanceLiquidBlockEntity lower) {
            double free = LiquidVolume.FULL - lower.cell().volume();
            if (free > 0.0 && source.transferTo(lower, Math.min(free, volume))) {
                wake(level, below);
                if (!source.cell().empty()) {
                    wake(level, pos);
                }
                return true;
            }
        } else if (!level.getBlockState(below).isCollisionShapeFullBlock(level, below)) {
            return false;
        }
        var neighbours = new ArrayList<SubstanceLiquidBlockEntity>(4);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(direction);
            if (level.hasChunkAt(next)
                    && level.getBlockEntity(next) instanceof SubstanceLiquidBlockEntity other
                    && other.cell().volume() + 1.0e-9 < volume) {
                neighbours.add(other);
            }
        }
        if (neighbours.isEmpty()) {
            return false;
        }
        neighbours.sort(Comparator.comparingDouble(other -> other.cell().volume()));
        double target = volume;
        int count = 1;
        for (var other : neighbours) {
            if (other.cell().volume() >= target) {
                break;
            }
            target += (other.cell().volume() - target) / ++count;
        }
        var recipients = neighbours.subList(0, count - 1);
        if (!source.levelWith(recipients, target)) {
            return false;
        }
        for (var recipient : recipients) {
            wake(level, recipient.getBlockPos());
        }
        wake(level, pos);
        for (Direction direction : Direction.values()) {
            if (direction == Direction.DOWN) {
                continue;
            }
            BlockPos next = pos.relative(direction);
            if (level.hasChunkAt(next)
                    && level.getBlockEntity(next) instanceof SubstanceLiquidBlockEntity donor
                    && (direction == Direction.UP || donor.cell().volume() > target + 1.0e-9)) {
                wake(level, next);
            }
        }
        return true;
    }

    private void wake(ServerLevel level, BlockPos pos) {
        level.scheduleTick(pos, level.getFluidState(pos).getType(), getTickDelay(level));
    }

    @Override
    protected Map<Direction, FluidState> getSpread(Level level, BlockPos pos, BlockState state) {
        Map<Direction, FluidState> directions = super.getSpread(level, pos, state);
        Flow flow = FLOW.get();
        if (flow != null) {
            flow.horizontal = flow.source.cell().volume() / (directions.size() + 1);
        }
        return directions;
    }

    @Override
    protected void spreadTo(LevelAccessor level, BlockPos pos, BlockState state,
                            Direction direction, FluidState fluidState) {
        if (!(level instanceof ServerLevel server)) {
            super.spreadTo(level, pos, state, direction, fluidState);
            return;
        }
        Flow flow = FLOW.get();
        if (!server.hasChunkAt(pos) || flow == null || flow.source.cell().empty() || !ContentField.get(server).cell(pos).empty()
                || server.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity) {
            return;
        }
        SubstanceLiquidBlockEntity from = flow.source;
        double wanted = direction == Direction.DOWN ? from.cell().volume()
                : Math.min(flow.horizontal, fluidState.getAmount() / (double) LiquidVolume.LEVELS);
        if (wanted <= 0.0) {
            return;
        }
        super.spreadTo(level, pos, state, direction, fluidState);
        if (from.cell().empty()
                || !(server.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity to)
                || !to.cell().empty()) {
            return;
        }
        from.transferTo(to, wanted);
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
