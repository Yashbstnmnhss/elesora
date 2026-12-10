package com.agsl.elesora.binding;

import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class FamilyGraphHolder {
    private static volatile Map<ResourceLocation, ResourceLocation> roots = Map.of();

    private FamilyGraphHolder() {
    }

    public static Map<ResourceLocation, ResourceLocation> get() {
        return roots;
    }

    public static void set(Map<ResourceLocation, ResourceLocation> value) {
        roots = value == null ? Map.of() : value;
    }

    public static ResourceLocation rootOf(ResourceLocation id) {
        return roots.get(id);
    }
}
