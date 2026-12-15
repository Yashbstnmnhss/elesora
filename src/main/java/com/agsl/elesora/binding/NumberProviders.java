package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public final class NumberProviders {
    private static volatile Map<ResourceLocation, NumberProvider> values = Map.of();
    private static volatile Map<ResourceLocation, NumberProvider> counts = Map.of();
    private static final AtomicLong REVISION = new AtomicLong();

    private NumberProviders() {
    }

    public static void set(Map<ResourceLocation, NumberProvider> valueProviders,
                           Map<ResourceLocation, NumberProvider> countProviders) {
        values = valueProviders == null ? Map.of() : Map.copyOf(valueProviders);
        counts = countProviders == null ? Map.of() : Map.copyOf(countProviders);
        REVISION.incrementAndGet();
    }

    public static long revision() {
        return REVISION.get();
    }

    public static double value(ResourceLocation id, ResourceLocation context, String salt) {
        if (id == null) {
            return 0.0;
        }
        NumberProvider provider = values.get(id);
        if (provider == null) {
            provider = counts.get(id);
        }
        return provider == null ? 0.0 : provider.resolve(context, salt);
    }

    public static boolean has(ResourceLocation id) {
        return id == null || (!values.containsKey(id) && !counts.containsKey(id));
    }

    public static int valuesSize() {
        return values.size();
    }

    public static int countsSize() {
        return counts.size();
    }

    public static void clear() {
        values = Map.of();
        counts = Map.of();
        REVISION.incrementAndGet();
    }
}
