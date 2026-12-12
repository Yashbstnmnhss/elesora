package com.agsl.elesora.presentation.client;

import net.minecraft.util.Mth;

import com.agsl.elesora.substance.element.Element;

public final class ElementColor {
    private ElementColor() {
    }

    public static int of(Element element) {
        Palette.ElementTint tint = PaletteHolder.get().element();
        float hue = (float) frac(element.affinity() * tint.hueAffinity()
                + element.energy() * tint.hueEnergy()
                + element.reactivity() * tint.hueReactivity()
                + element.cohesion() * tint.hueCohesion());
        float saturation = (float) (tint.saturationBase()
                + Math.min(tint.saturationMax(), element.reactivity() * tint.saturationScale()));
        float brightness = (float) (tint.brightnessBase()
                + Math.min(tint.brightnessMax(), element.cohesion() * tint.brightnessScale()));
        return 0xFF000000 | Mth.hsvToRgb(hue, saturation, brightness);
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

    public static int mix(int first, int second, float ratio) {
        int r1 = first >> 16 & 0xFF;
        int g1 = first >> 8 & 0xFF;
        int b1 = first & 0xFF;
        int r2 = second >> 16 & 0xFF;
        int g2 = second >> 8 & 0xFF;
        int b2 = second & 0xFF;
        int r = (int) (r1 + (r2 - r1) * ratio);
        int g = (int) (g1 + (g2 - g1) * ratio);
        int b = (int) (b1 + (b2 - b1) * ratio);
        return 0xFF000000 | r << 16 | g << 8 | b;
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
