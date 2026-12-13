package com.agsl.elesora.binding.medium;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MediumHolder {
    private static volatile Map<String, String> roles = Map.of();
    private static volatile Map<String, String> items = Map.of();

    private MediumHolder() {
    }

    public static void set(List<MediumSpec> media) {
        Map<String, String> map = new LinkedHashMap<>();
        Map<String, String> sources = new LinkedHashMap<>();
        for (MediumSpec medium : media) {
            map.put(medium.id(), medium.role());
            if (medium.item() != null) {
                sources.put(medium.id(), medium.item());
            }
        }
        roles = Map.copyOf(map);
        items = Map.copyOf(sources);
    }

    public static String roleOf(String medium) {
        return roles.get(medium);
    }

    public static String itemOf(String medium) {
        return items.get(medium);
    }

    public static int size() {
        return roles.size();
    }

    public static void clear() {
        roles = Map.of();
        items = Map.of();
    }
}
