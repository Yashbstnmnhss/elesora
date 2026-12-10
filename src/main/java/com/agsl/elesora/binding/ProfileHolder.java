package com.agsl.elesora.binding;

import java.util.Map;

public final class ProfileHolder {
    private static volatile Map<String, Map<String, Double>> profiles = Map.of();

    private ProfileHolder() {
    }

    public static void set(Map<String, Map<String, Double>> value) {
        profiles = value == null ? Map.of() : value;
    }

    public static Map<String, Double> profileOf(String key) {
        return profiles.getOrDefault(key, Map.of());
    }
}
