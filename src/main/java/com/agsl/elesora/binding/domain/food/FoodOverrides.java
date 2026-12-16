package com.agsl.elesora.binding.domain.food;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class FoodOverrides {
    private FoodOverrides() {
    }

    public static Map<ResourceLocation, FoodOverrideSpec> index(List<FoodOverrideSpec> overrides) {
        Map<ResourceLocation, FoodOverrideSpec> result =
                new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
        if (overrides != null) {
            for (FoodOverrideSpec override : overrides) {
                if (override != null && override.id() != null) {
                    result.put(override.id(), override);
                }
            }
        }
        return Collections.unmodifiableMap(result);
    }

    public static Map<ResourceLocation, FoodObservable> apply(
            Map<ResourceLocation, FoodObservable> generated,
            List<FoodOverrideSpec> overrides) {
        return apply(generated, index(overrides));
    }

    public static Map<ResourceLocation, FoodObservable> apply(
            Map<ResourceLocation, FoodObservable> generated,
            Map<ResourceLocation, FoodOverrideSpec> overrides) {
        Map<ResourceLocation, FoodObservable> result =
                new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
        if (generated != null) {
            result.putAll(generated);
        }
        if (overrides != null) {
            for (Map.Entry<ResourceLocation, FoodOverrideSpec> entry : overrides.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                result.put(entry.getKey(), entry.getValue().apply(result.get(entry.getKey())));
            }
        }
        return Collections.unmodifiableMap(result);
    }
}
