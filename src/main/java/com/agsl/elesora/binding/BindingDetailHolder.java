package com.agsl.elesora.binding;

public final class BindingDetailHolder {
    private static volatile int levels = 16;

    private BindingDetailHolder() {
    }

    public static int levels() {
        return levels;
    }

    public static void set(int value) {
        levels = Math.max(1, Math.min(64, value));
    }

    public static double quantize(double value) {
        int steps = levels;
        if (steps <= 1) {
            return value;
        }
        double scaled = Math.round(value * (steps - 1)) / (double) (steps - 1);
        return Math.max(0.0, Math.min(1.0, scaled));
    }
}
