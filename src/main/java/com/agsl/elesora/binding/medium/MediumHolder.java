package com.agsl.elesora.binding.medium;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MediumHolder {
    private static volatile Map<String, String> roles = Map.of();

    private MediumHolder() {
    }

    public static void set(List<MediumSpec> media) {
        Map<String, String> map = new LinkedHashMap<>();
        for (MediumSpec medium : media) {
            map.put(medium.id(), medium.role());
        }
        roles = Map.copyOf(map);
    }

    public static String roleOf(String medium) {
        return roles.get(medium);
    }

    public static int size() {
        return roles.size();
    }

    public static void clear() {
        roles = Map.of();
    }
}
