package com.agsl.elesora.binding.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;

public final class ColorRules {
    private static volatile List<Map.Entry<String, Integer>> colors = List.of();

    private ColorRules() {
    }

    public static void set(Map<String, String> raw) {
        List<Map.Entry<String, Integer>> parsed = new ArrayList<>();
        if (raw != null) {
            for (Map.Entry<String, String> entry : raw.entrySet()) {
                int rgb = parse(entry.getValue());
                if (rgb >= 0) {
                    parsed.add(Map.entry(entry.getKey(), rgb));
                }
            }
        }
        parsed.sort(Comparator.comparingInt((Map.Entry<String, Integer> entry) -> entry.getKey().length())
                .reversed());
        colors = List.copyOf(parsed);
    }

    public static int colorOf(ResourceLocation id) {
        String path = id.getPath();
        for (Map.Entry<String, Integer> entry : colors) {
            String token = entry.getKey();
            if (path.equals(token) || path.startsWith(token + "_")) {
                return entry.getValue();
            }
        }
        return -1;
    }

    public static int colorOf(String token) {
        for (Map.Entry<String, Integer> entry : colors) {
            if (entry.getKey().equals(token)) {
                return entry.getValue();
            }
        }
        return -1;
    }

    public static int size() {
        return colors.size();
    }

    public static Map<String, Integer> all() {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : colors) {
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private static int parse(String value) {
        if (value == null) {
            return -1;
        }
        String hex = value.startsWith("#") ? value.substring(1) : value;
        try {
            return Integer.parseInt(hex, 16) & 0xFFFFFF;
        } catch (NumberFormatException error) {
            return -1;
        }
    }
}
