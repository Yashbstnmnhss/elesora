package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class EquipmentHolder {
    private static volatile Map<ResourceLocation, EquipmentSpec> byId = Map.of();

    private EquipmentHolder() {
    }

    public static void set(List<EquipmentSpec> specs) {
        Map<ResourceLocation, EquipmentSpec> result = new LinkedHashMap<>();
        for (EquipmentSpec spec : specs) {
            result.put(spec.id(), spec);
        }
        byId = Collections.unmodifiableMap(result);
    }

    public static EquipmentSpec byId(ResourceLocation id) {
        return byId.get(id);
    }

    public static List<EquipmentSpec> all() {
        return List.copyOf(byId.values());
    }

    public static int size() {
        return byId.size();
    }

    public static void clear() {
        byId = Map.of();
    }
}
