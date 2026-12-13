package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ComponentHolder {
    private static volatile Map<ResourceLocation, List<ResourceLocation>> members = Map.of();

    private ComponentHolder() {
    }

    public static void set(List<List<ResourceLocation>> components) {
        Map<ResourceLocation, List<ResourceLocation>> mapping = new LinkedHashMap<>();
        for (List<ResourceLocation> component : components) {
            List<ResourceLocation> copy = List.copyOf(component);
            for (ResourceLocation id : copy) {
                mapping.put(id, copy);
            }
        }
        members = Map.copyOf(mapping);
    }

    public static List<ResourceLocation> componentOf(ResourceLocation id) {
        return members.getOrDefault(id, List.of(id));
    }

    public static int size() {
        return members.size();
    }

    public static void clear() {
        members = Map.of();
    }
}
