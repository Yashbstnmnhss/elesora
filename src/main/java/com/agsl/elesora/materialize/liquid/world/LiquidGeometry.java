package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.FluidRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class LiquidGeometry {
    private LiquidGeometry() {
    }

    public static double fullVolume() {
        double value = FluidRules.get().v1().world().sourceCellVolume();
        return Double.isFinite(value) && value > 0.0 ? value : 1.0;
    }

    public static double capacity(Level level, BlockPos pos) {
        return capacity(level.getBlockState(pos), level, pos);
    }

    public static LiquidFlowSystem.Geometry forLevel(Level level) {
        return pos -> level != null && pos != null && level.hasChunkAt(pos)
                && !level.isOutsideBuildHeight(pos) ? capacity(level, pos) : 0.0;
    }

    public static double capacity(BlockState state, BlockGetter level, BlockPos pos) {
        if (state == null) {
            return 0.0;
        }
        double full = fullVolume();
        if (CauldronWater.isWaterCauldron(state) || absorbent(state)) {
            return full;
        }
        if (state.getBlock() instanceof LiquidBlock) {
            return full;
        }
        if (state.isAir() || state.canBeReplaced() && !state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            return full;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            BlockGetter getter = level == null ? EmptyBlockGetter.INSTANCE : level;
            BlockPos query = pos == null ? BlockPos.ZERO : pos;
            return full * voidFraction(state.getShape(getter, query));
        }
        return 0.0;
    }

    public static boolean sealed(BlockState state) {
        return CauldronWater.isWaterCauldron(state) || absorbent(state);
    }

    private static boolean absorbent(BlockState state) {
        return state != null && AbsorbentSpec.Holder.match(state.getBlock()) != null;
    }

    public static double capacityFor(boolean free, boolean waterloggable, double voidFraction) {
        double full = fullVolume();
        if (free) {
            return full;
        }
        if (waterloggable) {
            return full * Math.max(0.0, Math.min(1.0, voidFraction));
        }
        return 0.0;
    }

    public static double voidFraction(VoxelShape shape) {
        if (shape == null || shape.isEmpty()) {
            return 1.0;
        }
        double solid = 0.0;
        for (AABB box : shape.toAabbs()) {
            solid += Math.max(0.0, box.maxX - box.minX)
                    * Math.max(0.0, box.maxY - box.minY)
                    * Math.max(0.0, box.maxZ - box.minZ);
        }
        return Math.max(0.0, 1.0 - Math.min(1.0, solid));
    }
}
