package com.agsl.elesora.binding.domain;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.trait.TraitValue;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public final class ColorRules {
    private static final ResourceLocation COLOR = ResourceLocation.parse("elesora:color");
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
        var trait = CompositionStore.identityOf(id)
                .map(identity -> identity.traits().values().get(COLOR)).orElse(null);
        if (trait != null) {
            return rgb(trait);
        }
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

    private static int rgb(TraitValue value) {
        if (!(value instanceof TraitValue.Vector vector) || vector.values().size() != 3
                || vector.values().stream().anyMatch(component -> component < 0 || component > 255)) {
            return -1;
        }
        var components = vector.values();
        return ((int) Math.round(components.get(0)) << 16)
                | ((int) Math.round(components.get(1)) << 8)
                | (int) Math.round(components.get(2));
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
