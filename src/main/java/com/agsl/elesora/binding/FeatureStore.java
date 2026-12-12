package com.agsl.elesora.binding;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class FeatureStore {
    private static final Map<String, Map<String, Double>> FEATURES = new ConcurrentHashMap<>();

    private FeatureStore() {
    }

    public static void put(String substance, Map<String, Double> features) {
        if (substance != null && features != null && !features.isEmpty()) {
            FEATURES.putIfAbsent(substance, features);
        }
    }

    public static Map<String, Double> get(String substance) {
        return FEATURES.getOrDefault(substance, Map.of());
    }

    public static void clear() {
        FEATURES.clear();
    }

    public static int size() {
        return FEATURES.size();
    }
}
