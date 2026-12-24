package com.agsl.elesora.presentation.client;

import net.minecraft.resources.ResourceLocation;

public final class FluidTextureUv {
    public static final ResourceLocation WATER_STILL =
            ResourceLocation.withDefaultNamespace("block/water_still");
    public static final ResourceLocation WATER_FLOW =
            ResourceLocation.withDefaultNamespace("block/water_flow");
    public static final ResourceLocation LAVA_STILL =
            ResourceLocation.withDefaultNamespace("block/lava_still");
    public static final ResourceLocation LAVA_FLOW =
            ResourceLocation.withDefaultNamespace("block/lava_flow");
    public static final int HOT_COLOR = 0xFFFFFF;
    private static final double FLOW_SPAN = 0.5;

    private FluidTextureUv() {
    }

    public static ResourceLocation top(boolean hot) {
        return hot ? LAVA_STILL : WATER_STILL;
    }

    public static ResourceLocation side(boolean hot) {
        return hot ? LAVA_FLOW : WATER_FLOW;
    }

    public static int color(boolean hot, int coolTint) {
        return hot ? HOT_COLOR : coolTint;
    }

    public static boolean verticalFace(float ny) {
        return Math.abs(ny) < 0.5F;
    }

    public static double[] map(float u0, float u1, float v0, float v1,
                               float nx, float ny, float nz,
                               double x, double y, double z) {
        double along;
        double vertical;
        if (Math.abs(ny) >= 0.5F) {
            along = x;
            vertical = z;
        } else if (Math.abs(nx) >= 0.5F) {
            along = z;
            vertical = y;
        } else {
            along = x;
            vertical = y;
        }
        double clampedAlong = clamp01(along);
        double clampedVertical = clamp01(vertical);
        if (verticalFace(ny)) {
            return new double[]{
                    u0 + (u1 - u0) * (clampedAlong * FLOW_SPAN),
                    v0 + (v1 - v0) * ((1.0 - clampedVertical) * FLOW_SPAN)
            };
        }
        return new double[]{
                u0 + (u1 - u0) * clampedAlong,
                v0 + (v1 - v0) * clampedVertical
        };
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
