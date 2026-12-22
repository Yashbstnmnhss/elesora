package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.ToDoubleFunction;
import java.util.Map;
import java.util.WeakHashMap;

public final class LiquidEntitySupport {
    private record WaterAnchor(long tick, CompositionData material) {}

    private static final Map<ServerLevel, WaterAnchor> WATER = new WeakHashMap<>();

    private LiquidEntitySupport() {
    }

    public static double surface(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return Double.NEGATIVE_INFINITY;
        }
        ContentField field = ContentField.get(level);
        var state = level.getBlockState(pos);
        if (!state.isAir() && (!field.nativeOwned(pos) || !(state.getBlock() instanceof LiquidBlock)
                || state.getBlock() instanceof SubstanceLiquidBlock)) {
            return Double.NEGATIVE_INFINITY;
        }
        ContentCell cell = field.cell(pos);
        return cell.empty() ? Double.NEGATIVE_INFINITY : pos.getY() + cell.volume();
    }

    public static boolean anchoredWater(ServerLevel level, ContentCell cell) {
        if (cell.empty() || cell.moles().size() != 1) {
            return false;
        }
        WaterAnchor cached = WATER.get(level);
        if (cached == null || cached.tick() != level.getGameTime()) {
            ResourceLocation item = ResourceLocation.tryParse(FluidRules.get().anchor("neutral").item());
            CompositionData material = item == null ? CompositionData.EMPTY : ReservoirHeat.compositionOf(item);
            cached = new WaterAnchor(level.getGameTime(), material);
            WATER.put(level, cached);
        }
        return !cached.material().empty() && cell.moles().containsKey(cached.material());
    }

    public static double waterSurface(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return Double.NEGATIVE_INFINITY;
        }
        ContentField field = ContentField.get(level);
        var state = level.getBlockState(pos);
        if (!state.isAir() && (!field.nativeOwned(pos) || !(state.getBlock() instanceof LiquidBlock)
                || state.getBlock() instanceof SubstanceLiquidBlock)) {
            return Double.NEGATIVE_INFINITY;
        }
        ContentCell cell = field.cell(pos);
        return anchoredWater(level, cell) ? pos.getY() + cell.volume() : Double.NEGATIVE_INFINITY;
    }

    public static double depth(AABB bounds, ToDoubleFunction<BlockPos> surface) {
        double depth = 0.0;
        for (int x = Mth.floor(bounds.minX); x < Mth.ceil(bounds.maxX); x++) {
            for (int y = Mth.floor(bounds.minY); y < Mth.ceil(bounds.maxY); y++) {
                for (int z = Mth.floor(bounds.minZ); z < Mth.ceil(bounds.maxZ); z++) {
                    double top = surface.applyAsDouble(new BlockPos(x, y, z));
                    if (top > bounds.minY && y < bounds.maxY) {
                        depth = Math.max(depth, Math.min(bounds.maxY, top) - bounds.minY);
                    }
                }
            }
        }
        return depth;
    }

    public static boolean coversEye(Vec3 eye, ToDoubleFunction<BlockPos> surface) {
        return surface.applyAsDouble(BlockPos.containing(eye)) > eye.y;
    }
}
