package com.agsl.elesora.binding;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.resources.ResourceLocation;

public final class PartLedger {
    private static volatile Map<ResourceLocation, List<ResourceLocation>> parts = Map.of();
    private static volatile Map<ResourceLocation, List<ResourceLocation>> slots = Map.of();

    private PartLedger() {
    }

    public static void put(ResourceLocation id, List<ResourceLocation> value) {
        if (id == null || value == null || value.isEmpty()) {
            return;
        }
        Map<ResourceLocation, List<ResourceLocation>> nextParts = new LinkedHashMap<>(parts);
        nextParts.put(id, List.copyOf(new LinkedHashSet<>(value)));
        parts = Collections.unmodifiableMap(nextParts);
        Map<ResourceLocation, List<ResourceLocation>> nextSlots = new LinkedHashMap<>(slots);
        nextSlots.put(id, List.copyOf(value));
        slots = Collections.unmodifiableMap(nextSlots);
    }

    public static List<ResourceLocation> partsOf(ResourceLocation id) {
        return parts.getOrDefault(id, List.of());
    }

    public static List<ResourceLocation> slotsOf(ResourceLocation id) {
        return slots.getOrDefault(id, List.of());
    }

    public static void remove(ResourceLocation id) {
        if (id == null || !parts.containsKey(id)) {
            return;
        }
        Map<ResourceLocation, List<ResourceLocation>> nextParts = new LinkedHashMap<>(parts);
        nextParts.remove(id);
        parts = Collections.unmodifiableMap(nextParts);
        Map<ResourceLocation, List<ResourceLocation>> nextSlots = new LinkedHashMap<>(slots);
        nextSlots.remove(id);
        slots = Collections.unmodifiableMap(nextSlots);
    }

    public static int size() {
        return parts.size();
    }

    public static void clear() {
        parts = Map.of();
        slots = Map.of();
    }

    public static Map<ResourceLocation, List<ResourceLocation>> all() {
        return Collections.unmodifiableMap(new TreeMap<>(parts));
    }

    public static Map<ResourceLocation, List<ResourceLocation>> slotsAll() {
        return Collections.unmodifiableMap(new TreeMap<>(slots));
    }
}
