package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

public final class RootHolder {
    private static volatile Map<ResourceLocation, ResourceLocation> roots = Map.of();

    private RootHolder() {
    }

    public static void set(Map<ResourceLocation, ResourceLocation> value) {
        roots = value == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(value));
    }

    public static ResourceLocation rootOf(ResourceLocation id) {
        return roots.get(id);
    }

    public static int size() {
        return roots.size();
    }

    public static Map<ResourceLocation, ResourceLocation> all() {
        return Collections.unmodifiableMap(new TreeMap<>(roots));
    }

    public static void clear() {
        roots = Map.of();
    }
}
