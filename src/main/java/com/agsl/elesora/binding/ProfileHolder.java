package com.agsl.elesora.binding;

import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class ProfileHolder {
    private static volatile Map<ResourceLocation, Map<String, Double>> profiles = Map.of();

    private ProfileHolder() {
    }

    public static void set(Map<ResourceLocation, Map<String, Double>> value) {
        profiles = value == null ? Map.of() : value;
    }

    public static Map<String, Double> profileOf(ResourceLocation id) {
        return profiles.getOrDefault(id, Map.of());
    }
}
