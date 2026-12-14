package com.agsl.elesora.binding.compile;

public final class BindingCompile {
    private static int depth;

    private BindingCompile() {
    }

    public static void begin() {
        depth++;
    }

    public static void end() {
        if (depth > 0) {
            depth--;
        }
    }

    public static boolean active() {
        return depth > 0;
    }
}
