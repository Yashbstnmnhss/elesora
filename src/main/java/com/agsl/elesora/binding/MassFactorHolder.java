package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class MassFactorHolder {
    private static volatile Map<ResourceLocation, Double> factors = Map.of();

    private MassFactorHolder() {
    }

    public static double factorOf(ResourceLocation id) {
        Double factor = factors.get(id);
        return factor == null ? Coefficients.value("mass_factor_default", id, 1.0) : factor;
    }

    public static void set(Map<ResourceLocation, Double> value) {
        factors = value == null ? Map.of() : value;
    }
}
