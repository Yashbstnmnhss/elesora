package com.agsl.elesora.client;

import net.minecraft.util.Mth;

import com.agsl.elesora.element.Element;

public final class ElementColor {
    private ElementColor() {
    }

    public static int of(Element element) {
        float hue = (float) frac(element.affinity() * 0.137
                + element.energy() * 0.089
                + element.reactivity() * 0.053
                + element.cohesion() * 0.031);
        float saturation = 0.32F + (float) Math.min(0.45, element.reactivity() * 0.045);
        float brightness = 0.52F + (float) Math.min(0.38, element.cohesion() * 0.038);
        return 0xFF000000 | Mth.hsvToRgb(hue, saturation, brightness);
    }

    public static int ofBond(Element first, Element second, double bondOrder) {
        double delta = Math.abs(first.affinity() - second.affinity());
        double energy = (first.energy() + second.energy()) * 0.5;
        double order = Math.max(1.0, bondOrder);
        float hue = (float) frac(0.52 + delta * 0.041 + order * 0.037 + energy * 0.011);
        float saturation = (float) Math.min(0.62, 0.20 + delta * 0.035 + order * 0.06);
        float brightness = (float) Math.min(0.80, 0.40 + order * 0.05 + delta * 0.012);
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
