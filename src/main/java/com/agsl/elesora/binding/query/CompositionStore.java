package com.agsl.elesora.binding.query;

import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class CompositionStore {
    private static final Map<ResourceLocation, List<ElementCount>> COMPOSITIONS = new ConcurrentHashMap<>();
    private static final AtomicLong REVISION = new AtomicLong();

    private CompositionStore() {
    }

    public static void put(ResourceLocation id, List<ElementCount> composition) {
        if (id != null && composition != null && !composition.isEmpty()) {
            COMPOSITIONS.put(id, List.copyOf(composition));
            REVISION.incrementAndGet();
        }
    }

    public static long revision() {
        return REVISION.get();
    }

    public static List<ElementCount> get(ResourceLocation id) {
        return COMPOSITIONS.getOrDefault(id, List.of());
    }

    public static void clear() {
        COMPOSITIONS.clear();
        REVISION.incrementAndGet();
    }

    public static Map<ResourceLocation, List<ElementCount>> all() {
        return Collections.unmodifiableMap(new TreeMap<>(COMPOSITIONS));
    }
}
