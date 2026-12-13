package com.agsl.elesora.binding.medium;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RoleHolder {
    private static volatile Map<String, RoleSpec> roles = Map.of();

    private RoleHolder() {
    }

    public static void set(List<RoleSpec> specs) {
        Map<String, RoleSpec> resolved = new LinkedHashMap<>();
        for (RoleSpec spec : specs) {
            resolved.put(spec.id(), spec);
        }
        roles = Map.copyOf(resolved);
    }

    public static RoleSpec of(String id) {
        return id == null ? null : roles.get(id);
    }

    public static int select(ElementTable table, String role) {
        RoleSpec spec = of(role);
        if (spec == null || table == null || table.elements().isEmpty()) {
            return -1;
        }
        if (spec.tag() != null) {
            int best = -1;
            for (Element element : table.elements()) {
                if (element.tags().contains(spec.tag()) && (best < 0 || element.index() < best)) {
                    best = element.index();
                }
            }
            return best;
        }
        int best = -1;
        double bestValue = 0.0;
        for (Element element : table.elements()) {
            double value = property(element, spec.property());
            if (best < 0 || ("max".equals(spec.order()) ? value > bestValue : value < bestValue)) {
                best = element.index();
                bestValue = value;
            }
        }
        return best;
    }

    private static double property(Element element, String property) {
        return switch (property) {
            case "valence" -> element.valence();
            case "affinity" -> element.affinity();
            case "cohesion" -> element.cohesion();
            case "reactivity" -> element.reactivity();
            case "energy" -> element.energy();
            default -> 0.0;
        };
    }

    public static int size() {
        return roles.size();
    }

    public static void clear() {
        roles = Map.of();
    }
}
