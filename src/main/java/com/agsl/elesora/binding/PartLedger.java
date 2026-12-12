package com.agsl.elesora.binding;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class PartLedger {
    private static volatile Map<ResourceLocation, List<ResourceLocation>> parts = Map.of();

    private PartLedger() {
    }

    public static void put(ResourceLocation id, List<ResourceLocation> value) {
        if (id == null || value == null || value.isEmpty()) {
            return;
        }
        Map<ResourceLocation, List<ResourceLocation>> next = new LinkedHashMap<>(parts);
        next.put(id, List.copyOf(value));
        parts = Map.copyOf(next);
    }

    public static List<ResourceLocation> partsOf(ResourceLocation id) {
        return parts.getOrDefault(id, List.of());
    }

    public static void remove(ResourceLocation id) {
        if (id == null || !parts.containsKey(id)) {
            return;
        }
        Map<ResourceLocation, List<ResourceLocation>> next = new LinkedHashMap<>(parts);
        next.remove(id);
        parts = Map.copyOf(next);
    }

    public static int size() {
        return parts.size();
    }

    public static void clear() {
        parts = Map.of();
    }

    public static Map<ResourceLocation, List<ResourceLocation>> all() {
        return Collections.unmodifiableMap(parts);
    }
}
