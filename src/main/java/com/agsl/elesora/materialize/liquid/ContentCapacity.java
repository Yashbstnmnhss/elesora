package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.query.Porosity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class ContentCapacity {
    private ContentCapacity() {
    }

    public static double of(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof SubstanceLiquidBlock) {
            return 0.0;
        }
        if (state.getBlock() instanceof ContentDisplayBlock) {
            return LiquidVolume.FULL;
        }
        if (free(state)) {
            return LiquidVolume.FULL;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED)) {
            return LiquidVolume.FULL;
        }
        AbsorbentSpec absorbent = AbsorbentSpec.Holder.match(state.getBlock());
        if (absorbent != null) {
            return Math.max(0.0, Math.min(LiquidVolume.FULL, absorbent.capacity()));
        }
        return Math.max(0.0, Math.min(LiquidVolume.FULL, Porosity.of(state)));
    }

    public static boolean free(Level level, BlockPos pos) {
        return free(level.getBlockState(pos));
    }

    public static boolean free(BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }
}
