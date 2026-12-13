package com.agsl.elesora.binding.source;

import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SourceHolder {
    private static volatile Map<ResourceLocation, String> origins = Map.of();

    private SourceHolder() {
    }

    public static void set(List<SourceSpec> specs) {
        Map<ResourceLocation, String> resolved = new LinkedHashMap<>();
        for (SourceSpec spec : specs) {
            for (ResourceLocation item : spec.items()) {
                resolved.put(item, spec.origin());
            }
        }
        origins = Map.copyOf(resolved);
    }

    public static boolean has(ResourceLocation id) {
        return origins.containsKey(id);
    }

    public static String originOf(ResourceLocation id) {
        return origins.get(id);
    }

    public static int size() {
        return origins.size();
    }

    public static void clear() {
        origins = Map.of();
    }
}
