package com.agsl.elesora.binding;

import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class MassFactorHolder {
    private static volatile Map<ResourceLocation, Double> factors = Map.of();

    private MassFactorHolder() {
    }

    public static double factorOf(ResourceLocation id) {
        return factors.getOrDefault(id, 1.0);
    }

    public static void set(Map<ResourceLocation, Double> value) {
        factors = value == null ? Map.of() : value;
    }
}
