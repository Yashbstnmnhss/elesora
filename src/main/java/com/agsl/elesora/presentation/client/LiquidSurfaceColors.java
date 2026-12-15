package com.agsl.elesora.presentation.client;

import java.util.ArrayList;
import java.util.List;

final class LiquidSurfaceColors {
    static final int MAX_RIMS = 4;

    private LiquidSurfaceColors() {
    }

    static List<Integer> rims(int[] tints, int uppermost) {
        if (tints == null || uppermost < 0 || uppermost >= tints.length) {
            return List.of();
        }
        if (uppermost == 0) {
            return List.of(meniscus(tints[0]));
        }
        List<Integer> rims = new ArrayList<>(Math.min(MAX_RIMS, uppermost));
        int upper = tints[uppermost];
        for (int index = uppermost - 1; index >= 0 && rims.size() < MAX_RIMS; index--) {
            int lower = tints[index];
            rims.add(interfaceTint(upper, lower));
            upper = lower;
        }
        return List.copyOf(rims);
    }

    static int meniscus(int tint) {
        return scale(tint, 1.35);
    }

    static int interfaceTint(int upper, int lower) {
        if (Math.abs(luminance(upper) - luminance(lower)) >= 48.0) {
            return lower;
        }
        return luminance(upper) > 128.0 ? scale(lower, 0.55) : scale(lower, 1.45);
    }

    static double luminance(int tint) {
        return ((tint >> 16) & 0xFF) * 0.299 + ((tint >> 8) & 0xFF) * 0.587
                + (tint & 0xFF) * 0.114;
    }

    static int scale(int tint, double factor) {
        int red = (int) Math.max(0, Math.min(255, Math.round(((tint >> 16) & 0xFF) * factor)));
        int green = (int) Math.max(0, Math.min(255, Math.round(((tint >> 8) & 0xFF) * factor)));
        int blue = (int) Math.max(0, Math.min(255, Math.round((tint & 0xFF) * factor)));
        return red << 16 | green << 8 | blue;
    }
}
