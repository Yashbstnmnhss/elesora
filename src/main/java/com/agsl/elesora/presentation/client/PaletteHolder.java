package com.agsl.elesora.presentation.client;

public final class PaletteHolder {
    private static volatile Palette palette = Palette.DEFAULT;

    private PaletteHolder() {
    }

    public static Palette get() {
        return palette;
    }

    public static void set(Palette value) {
        palette = value == null ? Palette.DEFAULT : value;
    }
}
