package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.query.Porosity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ContentCapacity {
    private ContentCapacity() {
    }

    public static double of(Level level, BlockPos pos) {
        return of(level.getBlockState(pos), level, pos);
    }

    public static double of(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.getBlock() instanceof SubstanceLiquidBlock) {
            return 0.0;
        }
        if (state.getBlock() instanceof ContentDisplayBlock) {
            return LiquidVolume.FULL;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            return LiquidVolume.FULL * voidFraction(level, pos, state);
        }
        if (free(state)) {
            return LiquidVolume.FULL;
        }
        double shapeVoid = voidFraction(level, pos, state);
        if (shapeVoid > 1.0e-6 && shapeVoid < 0.999) {
            return 0.0;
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
        return state.isAir() || state.canBeReplaced() && !state.hasProperty(BlockStateProperties.WATERLOGGED);
    }

    public static double voidFraction(BlockGetter level, BlockPos pos, BlockState state) {
        VoxelShape shape = state.getShape(level, pos);
        if (shape.isEmpty()) {
            return 1.0;
        }
        double solid = 0.0;
        for (AABB box : shape.toAabbs()) {
            solid += (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
        }
        double free = 1.0 - Math.min(1.0, solid);
        return Math.max(0.0, free);
    }

    public static boolean containedVoid(BlockState state, BlockGetter level, BlockPos pos) {
        if (!state.hasProperty(BlockStateProperties.WATERLOGGED)
                || !state.getValue(BlockStateProperties.WATERLOGGED)) {
            return false;
        }
        double free = voidFraction(level, pos, state);
        return free > 1.0e-6 && free < 0.999;
    }
}
