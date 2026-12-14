package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class PredicateSpecs {
    private static volatile Map<ResourceLocation, JsonElement> specs = Map.of();

    private PredicateSpecs() {
    }

    public static void set(Map<ResourceLocation, JsonElement> value) {
        specs = value == null ? Map.of() : Map.copyOf(value);
    }

    public static JsonElement get(ResourceLocation id) {
        return id == null ? null : specs.get(id);
    }

    public static JsonElement get(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? null : get(key);
    }

    public static int size() {
        return specs.size();
    }

    public static Map<ResourceLocation, JsonElement> all() {
        return specs;
    }
}
