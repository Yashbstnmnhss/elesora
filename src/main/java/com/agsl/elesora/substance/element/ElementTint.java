package com.agsl.elesora.substance.element;

import net.minecraft.util.Mth;

public final class ElementTint {
    private ElementTint() {
    }

    public static int of(Element element) {
        return of(element, ElementTintRules.DEFAULT);
    }

    public static int of(Element element, ElementTintRules rules) {
        return of(element.affinity(), element.cohesion(), element.reactivity(), element.energy(), rules);
    }

    public static int of(double affinity, double cohesion, double reactivity, double energy,
                         ElementTintRules rules) {
        ElementTintRules tint = rules == null ? ElementTintRules.DEFAULT : rules;
        float hue = (float) frac(affinity * tint.hueAffinity()
                + energy * tint.hueEnergy()
                + reactivity * tint.hueReactivity()
                + cohesion * tint.hueCohesion());
        float saturation = (float) (tint.saturationBase()
                + Math.min(tint.saturationMax(), reactivity * tint.saturationScale()));
        float brightness = (float) (tint.brightnessBase()
                + Math.min(tint.brightnessMax(), cohesion * tint.brightnessScale()));
        return 0xFF000000 | Mth.hsvToRgb(hue, saturation, brightness);
    }

    private static double frac(double value) {
        return value - Math.floor(value);
    }
}
