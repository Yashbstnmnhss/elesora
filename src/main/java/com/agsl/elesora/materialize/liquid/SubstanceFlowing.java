package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

public abstract class SubstanceFlowing extends BaseFlowingFluid {
    private static final ThreadLocal<LiquidProperties> CURRENT = new ThreadLocal<>();

    protected SubstanceFlowing(Properties properties) {
        super(properties);
    }

    @Override
    public void tick(Level level, BlockPos pos, FluidState state) {
        CURRENT.set(LiquidProbe.properties(level, pos));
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
