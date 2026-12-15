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

public abstract class SubstanceFlowing extends BaseFlowingFluid {
    private static final ThreadLocal<LiquidProperties> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<BlockPos> CURRENT_POS = new ThreadLocal<>();

    protected SubstanceFlowing(Properties properties) {
        super(properties);
    }

    @Override
    public void tick(Level level, BlockPos pos, FluidState state) {
        CURRENT.set(LiquidProbe.properties(level, pos));
        CURRENT_POS.set(pos);
        try {
            if (!state.isSource()
                    && level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && !holder.cell().empty()) {
                this.spread(level, pos, state);
                return;
            }
            super.tick(level, pos, state);
        } finally {
            CURRENT.remove();
            CURRENT_POS.remove();
        }
    }

    @Override
    protected void spreadTo(LevelAccessor level, BlockPos pos, BlockState state,
                            Direction direction, FluidState fluidState) {
        if (!(level instanceof ServerLevel server)) {
            super.spreadTo(level, pos, state, direction, fluidState);
            return;
        }
        BlockPos source = CURRENT_POS.get();
        if (source == null
                || !(server.getBlockEntity(source) instanceof SubstanceLiquidBlockEntity from)) {
            super.spreadTo(level, pos, state, direction, fluidState);
            return;
        }
        if (from.cell().empty()) {
            return;
        }
        double wanted = fluidState.getAmount() / (double) LiquidVolume.LEVELS;
        super.spreadTo(level, pos, state, direction, fluidState);
        if (wanted <= 0.0
                || !(server.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity to)
                || !to.cell().empty()) {
            return;
        }
        ContentCell portion = from.drain(wanted);
        if (!portion.empty()) {
            to.setCell(portion);
        }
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
