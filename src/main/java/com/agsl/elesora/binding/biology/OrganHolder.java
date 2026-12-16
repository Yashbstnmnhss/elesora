package com.agsl.elesora.binding.biology;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class OrganHolder {
    private static volatile List<OrganSpec> specs = List.of();

    private OrganHolder() {
    }

    public static void set(List<OrganSpec> value) {
        List<OrganSpec> ordered = value == null ? List.of()
                : value.stream().sorted(Comparator.comparing(spec -> spec.id().toString())).toList();
        specs = List.copyOf(ordered);
    }

    public static void clear() {
        specs = List.of();
    }

    public static List<OrganSpec> all() {
        return specs;
    }

    public static int size() {
        return specs.size();
    }

    public static OrganSpec byId(ResourceLocation id) {
        for (OrganSpec spec : specs) {
            if (spec.id().equals(id)) {
                return spec;
            }
        }
        return null;
    }

    public static List<OrganSpec> matches(ResourceLocation item, Set<String> itemTags) {
        List<OrganSpec> result = new ArrayList<>();
        for (OrganSpec spec : specs) {
            if (spec.matches(item, itemTags)) {
                result.add(spec);
            }
        }
        return List.copyOf(result);
    }

    public static String label(ResourceLocation id) {
        OrganSpec spec = id == null ? null : byId(id);
        return spec == null ? "" : spec.id().getPath();
    }
}
