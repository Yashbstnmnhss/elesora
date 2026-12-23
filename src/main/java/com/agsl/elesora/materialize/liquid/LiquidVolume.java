package com.agsl.elesora.materialize.liquid;

public final class LiquidVolume {
    public static final double FULL = 1.0;
    public static final int LEVELS = 8;

    private LiquidVolume() {
    }

    public static double ofLevel(int level) {
        if (level <= 0 || level >= LEVELS) {
            return FULL;
        }
        return (LEVELS - level) / (double) LEVELS;
    }

    public static int toLevel(double volume) {
        if (volume >= FULL) {
            return 0;
        }
        if (volume <= 0.0) {
            return LEVELS;
        }
        int level = (int) Math.round(LEVELS - volume * LEVELS);
        return Math.max(1, Math.min(LEVELS - 1, level));
    }

    public static double clamp(double volume) {
        return Math.max(0.0, Math.min(FULL, volume));
    }

    public static int flowAmount(double volume) {
        if (volume >= FULL - 1.0e-9) {
            return LEVELS;
        }
        if (volume <= 1.0e-9) {
            return 0;
        }
        return Math.max(1, Math.min(LEVELS - 1, (int) Math.round(volume * LEVELS)));
    }

    public static double surfaceHeight(double volume) {
        int amount = flowAmount(volume);
        return amount <= 0 ? 0.0 : amount / (double) (LEVELS + 1);
    }
}
