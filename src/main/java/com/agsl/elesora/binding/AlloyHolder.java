package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AlloyHolder {
    private static volatile Map<ResourceLocation, AlloySpec> byResult = Map.of();

    private AlloyHolder() {
    }

    public static void set(List<AlloySpec> alloys) {
        Map<ResourceLocation, AlloySpec> result = new LinkedHashMap<>();
        for (AlloySpec alloy : alloys) {
            result.put(alloy.id(), alloy);
        }
        byResult = Collections.unmodifiableMap(result);
    }

    public static AlloySpec byResult(ResourceLocation result) {
        return byResult.get(result);
    }

    public static Bundle bundleOf(ResourceLocation result) {
        AlloySpec alloy = byResult.get(result);
        return alloy == null ? Bundle.EMPTY : alloy.bundle();
    }

    public static List<AlloySpec> all() {
        return List.copyOf(byResult.values());
    }

    public static int size() {
        return byResult.size();
    }

    public static void clear() {
        byResult = Map.of();
    }
}
