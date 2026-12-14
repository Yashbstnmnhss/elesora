package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

public final class Coefficients {
    private Coefficients() {
    }

    public static double value(String key, ResourceLocation context, double fallback) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("elesora", "values/" + key);
        if (NumberProviders.has(id)) {
            return fallback;
        }
        double value = NumberProviders.value(id, context, "coefficient");
        return value > 0.0 ? value : fallback;
    }

    public static int count(String key, ResourceLocation context, int fallback) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("elesora", "counts/" + key);
        if (NumberProviders.has(id)) {
            return fallback;
        }
        int value = (int) Math.round(NumberProviders.value(id, context, "coefficient"));
        return value > 0 ? value : fallback;
    }
}
