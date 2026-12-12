package com.agsl.elesora.presentation.lang;

import java.util.Map;

public final class LocalizedNames {
    private static Map<String, Map<String, String>> byLanguage = Map.of();

    private LocalizedNames() {
    }

    public static void set(Map<String, Map<String, String>> names) {
        byLanguage = names;
    }

    public static String get(String language, String key) {
        return byLanguage.getOrDefault(language, Map.of()).getOrDefault(key, key);
    }

    public static boolean hasLanguage(String language) {
        return byLanguage.containsKey(language);
    }
}
