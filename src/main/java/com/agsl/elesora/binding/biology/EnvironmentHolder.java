package com.agsl.elesora.binding.biology;

import net.minecraft.resources.ResourceLocation;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class EnvironmentHolder {
    private static volatile List<EnvironmentSpec> specs = List.of();

    private EnvironmentHolder() {
    }

    public static void set(List<EnvironmentSpec> value) {
        List<EnvironmentSpec> ordered = value == null ? List.of()
                : value.stream().sorted(Comparator.comparing(spec -> spec.id().toString())).toList();
        specs = List.copyOf(ordered);
    }

    public static void clear() {
        specs = List.of();
    }

    public static List<EnvironmentSpec> all() {
        return specs;
    }

    public static int size() {
        return specs.size();
    }

    public static EnvironmentSpec byId(ResourceLocation id) {
        for (EnvironmentSpec spec : specs) {
            if (spec.id().equals(id)) {
                return spec;
            }
        }
        return null;
    }

    public static EnvironmentSpec derive(String category, ResourceLocation dimension,
                                         ResourceLocation defaultId) {
        return derive(category, dimension, Set.of(), defaultId);
    }

    public static EnvironmentSpec derive(String category, ResourceLocation dimension,
                                         Set<String> traits, ResourceLocation defaultId) {
        for (EnvironmentSpec spec : specs) {
            if (!spec.dimensions().isEmpty() && spec.matchesDimension(dimension)) {
                return spec;
            }
        }
        for (EnvironmentSpec spec : specs) {
            if (!spec.categories().isEmpty() && spec.matchesCategory(category)) {
                return spec;
            }
        }
        if (traits != null && !traits.isEmpty()) {
            for (EnvironmentSpec spec : specs) {
                if (traits.contains(spec.id().getPath())) {
                    return spec;
                }
                for (String trait : traits) {
                    if (spec.matchesCategory(trait)) {
                        return spec;
                    }
                }
            }
        }
        return defaultId == null ? null : byId(defaultId);
    }

    public static String label(ResourceLocation id) {
        EnvironmentSpec spec = id == null ? null : byId(id);
        return spec == null ? "" : spec.id().getPath();
    }
}
