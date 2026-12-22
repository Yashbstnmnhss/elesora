package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

public final class LiquidBoatSupport {
    private LiquidBoatSupport() {
    }

    public static double surface(ServerLevel level, AABB bounds) {
        return surfaceAtHeight(level, bounds, bounds.minY);
    }

    public static double surfaceAtHeight(ServerLevel level, AABB bounds, double height) {
        if (!FluidRules.get().canSwim()) {
            return Double.NEGATIVE_INFINITY;
        }
        double surface = Double.NEGATIVE_INFINITY;
        int y = Mth.floor(height);
        for (int x = Mth.floor(bounds.minX); x < Mth.ceil(bounds.maxX); x++) {
            for (int z = Mth.floor(bounds.minZ); z < Mth.ceil(bounds.maxZ); z++) {
                BlockPos pos = new BlockPos(x, y, z);
                surface = Math.max(surface, LiquidEntitySupport.surface(level, pos));
            }
        }
        return surface;
    }
}
