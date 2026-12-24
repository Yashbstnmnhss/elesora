package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.materialize.liquid.FluidRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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

    public static double capacityFor(ElementTable table, FluidContent content, BlockState state,
                                     BlockGetter level, BlockPos pos) {
        if (state == null) {
            return 0.0;
        }
        if (table != null && content != null && !content.empty()
                && state.hasProperty(BlockStateProperties.WATERLOGGED)
                && !(state.getBlock() instanceof LiquidBlock)
                && FluidProperties.of(table, content).hot()) {
            return 0.0;
        }
        return capacity(state, level, pos);
    }

    public static double capacity(BlockState state, BlockGetter level, BlockPos pos) {
        if (state == null) {
            return 0.0;
        }
        double full = fullVolume();
        if (CauldronWater.isWaterCauldron(state) || absorbent(state)) {
            return full;
        }
        if (state.getBlock() instanceof LiquidBlock || state.getBlock() instanceof BaseFireBlock
                || state.getBlock() instanceof BubbleColumnBlock) {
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

    public static double openFraction(BlockState state, BlockGetter level, BlockPos pos,
                                      Direction direction) {
        if (state == null || direction == null || !state.hasProperty(BlockStateProperties.WATERLOGGED)
                || state.getBlock() instanceof LiquidBlock) {
            return 1.0;
        }
        return faceOpen(state, level, pos, direction);
    }

    public static double faceOpen(BlockState state, BlockGetter level, BlockPos pos,
                                  Direction direction) {
        if (state == null || direction == null) {
            return 1.0;
        }
        BlockGetter getter = level == null ? EmptyBlockGetter.INSTANCE : level;
        BlockPos query = pos == null ? BlockPos.ZERO : pos;
        return faceOpen(state.getShape(getter, query), direction);
    }

    static double faceOpen(VoxelShape shape, Direction direction) {
        if (shape == null || shape.isEmpty() || direction == null) {
            return 1.0;
        }
        int open = 0;
        int total = 0;
        for (int a = 0; a < 4; a++) {
            double u = 0.125 + a * 0.25;
            for (int b = 0; b < 4; b++) {
                double v = 0.125 + b * 0.25;
                double x;
                double y;
                double z;
                switch (direction) {
                    case UP -> {
                        x = u;
                        y = 1.0;
                        z = v;
                    }
                    case DOWN -> {
                        x = u;
                        y = 0.0;
                        z = v;
                    }
                    case NORTH -> {
                        x = u;
                        y = v;
                        z = 0.0;
                    }
                    case SOUTH -> {
                        x = u;
                        y = v;
                        z = 1.0;
                    }
                    case WEST -> {
                        x = 0.0;
                        y = v;
                        z = u;
                    }
                    default -> {
                        x = 1.0;
                        y = v;
                        z = u;
                    }
                }
                total++;
                if (!inside(shape, x, y, z)) {
                    open++;
                }
            }
        }
        return total == 0 ? 1.0 : open / (double) total;
    }

    private static boolean inside(VoxelShape shape, double x, double y, double z) {
        for (AABB box : shape.toAabbs()) {
            if (x >= box.minX - 1.0e-6 && x <= box.maxX + 1.0e-6
                    && y >= box.minY - 1.0e-6 && y <= box.maxY + 1.0e-6
                    && z >= box.minZ - 1.0e-6 && z <= box.maxZ + 1.0e-6) {
                return true;
            }
        }
        return false;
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

    public static double surfaceElevation(BlockState state, BlockGetter level, BlockPos pos,
                                           double volume, double capacity, double surfaceScale) {
        double ratio = capacity <= 1.0e-9 ? 0.0 : Math.max(0.0, Math.min(1.0, volume / capacity));
        if (state != null && state.hasProperty(BlockStateProperties.WATERLOGGED)
                && !(state.getBlock() instanceof LiquidBlock)) {
            BlockGetter getter = level == null ? EmptyBlockGetter.INSTANCE : level;
            BlockPos query = pos == null ? BlockPos.ZERO : pos;
            double[] bounds = containedVoidBounds(state.getShape(getter, query));
            double base = bounds[0];
            double span = Math.max(0.0, bounds[1] - base);
            double top = base + ratio * span;
            return Math.min(top, Math.max(base, surfaceScale));
        }
        return ratio * surfaceScale;
    }

    private static final int BOUND_GRID = 16;
    private static final Map<VoxelShape, double[]> CONTAINED_BOUNDS = new ConcurrentHashMap<>();

    static double[] containedVoidBounds(VoxelShape shape) {
        if (shape == null || shape.isEmpty()) {
            return new double[]{0.0, 1.0};
        }
        return CONTAINED_BOUNDS.computeIfAbsent(shape, LiquidGeometry::computeContainedVoidBounds);
    }

    private static double[] computeContainedVoidBounds(VoxelShape shape) {
        double step = 1.0 / BOUND_GRID;
        int low = -1;
        int high = -1;
        for (int y = 0; y < BOUND_GRID; y++) {
            boolean voidLayer = false;
            double sampleY = (y + 0.5) * step;
            for (int x = 0; x < BOUND_GRID && !voidLayer; x++) {
                double sampleX = (x + 0.5) * step;
                for (int z = 0; z < BOUND_GRID; z++) {
                    if (!inside(shape, sampleX, sampleY, (z + 0.5) * step)) {
                        voidLayer = true;
                        break;
                    }
                }
            }
            if (voidLayer) {
                if (low < 0) {
                    low = y;
                }
                high = y + 1;
            }
        }
        if (low < 0) {
            return new double[]{0.0, 1.0};
        }
        return new double[]{low * step, high * step};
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
