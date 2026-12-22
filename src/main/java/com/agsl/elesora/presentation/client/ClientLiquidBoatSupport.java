package com.agsl.elesora.presentation.client;

import com.agsl.elesora.materialize.liquid.FluidRules;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

public final class ClientLiquidBoatSupport {
    private ClientLiquidBoatSupport() {
    }

    public static double surface(ClientLevel level, AABB bounds) {
        return surfaceAtHeight(level, bounds, bounds.minY);
    }

    public static double surfaceAtHeight(ClientLevel level, AABB bounds, double height) {
        if (!FluidRules.get().canSwim()) {
            return Double.NEGATIVE_INFINITY;
        }
        double surface = Double.NEGATIVE_INFINITY;
        int y = Mth.floor(height);
        for (int x = Mth.floor(bounds.minX); x < Mth.ceil(bounds.maxX); x++) {
            for (int z = Mth.floor(bounds.minZ); z < Mth.ceil(bounds.maxZ); z++) {
                BlockPos pos = new BlockPos(x, y, z);
                surface = Math.max(surface, ClientLiquidEntitySupport.surface(level, pos));
            }
        }
        return surface;
    }
}
