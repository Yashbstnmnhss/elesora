package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StorageHolder {
    private static volatile Map<ResourceLocation, StorageSpec> byBlock = Map.of();

    private StorageHolder() {
    }

    public static void set(List<StorageSpec> specs) {
        Map<ResourceLocation, StorageSpec> result = new LinkedHashMap<>();
        for (StorageSpec spec : specs) {
            result.put(spec.block(), spec);
        }
        byBlock = Collections.unmodifiableMap(result);
    }

    public static StorageSpec byBlock(ResourceLocation block) {
        return byBlock.get(block);
    }

    public static List<StorageSpec> all() {
        return List.copyOf(byBlock.values());
    }

    public static int size() {
        return byBlock.size();
    }

    public static void clear() {
        byBlock = Map.of();
    }
}
