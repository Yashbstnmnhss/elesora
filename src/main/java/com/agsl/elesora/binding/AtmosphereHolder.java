package com.agsl.elesora.binding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class AtmosphereHolder {
    private static volatile Map<ResourceLocation, AtmosphereSpec> atmospheres = Map.of();

    private AtmosphereHolder() {
    }

    public static void set(List<AtmosphereSpec> value) {
        Map<ResourceLocation, AtmosphereSpec> map = new LinkedHashMap<>();
        for (AtmosphereSpec spec : value) {
            map.put(spec.id(), spec);
        }
        atmospheres = Map.copyOf(map);
    }

    public static AtmosphereSpec of(ResourceLocation id) {
        return atmospheres.get(id);
    }

    public static int size() {
        return atmospheres.size();
    }

    public static void clear() {
        atmospheres = Map.of();
    }
}
