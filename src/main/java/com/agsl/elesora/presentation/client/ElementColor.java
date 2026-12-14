package com.agsl.elesora.presentation.client;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTint;
import net.minecraft.util.Mth;

public final class ElementColor {
    private ElementColor() {
    }

    public static int of(Element element) {
        return ElementTint.of(element, PaletteHolder.get().element());
    }

    public static int ofBond(Element first, Element second, double bondOrder) {
        Palette.BondTint tint = PaletteHolder.get().bond();
        double delta = Math.abs(first.affinity() - second.affinity());
        double energy = (first.energy() + second.energy()) * 0.5;
        double order = Math.max(1.0, bondOrder);
        float hue = (float) frac(tint.hueBase() + delta * tint.hueDelta()
                + order * tint.hueOrder() + energy * tint.hueEnergy());
        float saturation = (float) Math.min(tint.saturationMax(),
                tint.saturationBase() + delta * tint.saturationDelta() + order * tint.saturationOrder());
        float brightness = (float) Math.min(tint.brightnessMax(),
                tint.brightnessBase() + order * tint.brightnessOrder() + delta * tint.brightnessDelta());
        return 0xFF000000 | Mth.hsvToRgb(hue, saturation, brightness);
    }

    public static int shade(int color, double factor) {
        int r = (int) Math.min(255, ((color >> 16) & 0xFF) * factor);
        int g = (int) Math.min(255, ((color >> 8) & 0xFF) * factor);
        int b = (int) Math.min(255, (color & 0xFF) * factor);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static double frac(double value) {
        return value - Math.floor(value);
    }
}
