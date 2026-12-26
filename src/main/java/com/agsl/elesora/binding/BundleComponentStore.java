package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public final class BundleComponentStore {
    private static volatile Map<String, List<ElementCount>> components = Map.of();
    private static volatile boolean frozen;

    private BundleComponentStore() {}

    public static void install(Map<String, List<ElementCount>> values) {
        var copy = new TreeMap<String, List<ElementCount>>();
        values.forEach((key, counts) -> {
            if (key.isBlank() || counts.stream().anyMatch(c -> c.elementIndex() < 0 || c.variantId() < 0 || c.count() <= 0)) {
                throw new IllegalArgumentException("Invalid frozen bundle component " + key);
            }
            copy.put(key, new SpeciesIdentity(counts, Optional.empty()).counts());
        });
        components = Collections.unmodifiableMap(copy);
        frozen = true;
    }

    public static Optional<List<ElementCount>> get(String key) {
        return Optional.ofNullable(components.get(key));
    }

    public static boolean frozen() {
        return frozen;
    }

    public static Map<String, List<ElementCount>> all() {
        return components;
    }

    public static void clear() {
        components = Map.of();
        frozen = false;
    }
}
