package com.agsl.elesora.client;

import net.minecraft.util.Mth;

import com.agsl.elesora.element.Element;

public final class ElementColor {
    private ElementColor() {
    }

    public static int of(Element element) {
        float hue = (float) ((element.affinity() * 0.06 + element.energy() * 0.03) % 1.0);
        float saturation = 0.30F + (float) (element.reactivity() / 10.0) * 0.40F;
        float brightness = 0.50F + (float) (element.cohesion() / 10.0) * 0.40F;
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
}
