package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GeoEnvironmentHolder {
    private static volatile Map<ResourceLocation, GeoEnvironmentSpec> byId = Map.of();

    private GeoEnvironmentHolder() {
    }

    public static void set(List<GeoEnvironmentSpec> specs) {
        Map<ResourceLocation, GeoEnvironmentSpec> result = new LinkedHashMap<>();
        for (GeoEnvironmentSpec spec : specs) {
            result.put(spec.id(), spec);
        }
        byId = Collections.unmodifiableMap(result);
    }

    public static GeoEnvironmentSpec byId(ResourceLocation id) {
        return byId.get(id);
    }

    public static List<GeoEnvironmentSpec> all() {
        return List.copyOf(byId.values());
    }

    public static int size() {
        return byId.size();
    }

    public static void clear() {
        byId = Map.of();
    }
}
