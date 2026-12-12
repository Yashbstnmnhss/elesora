package com.agsl.elesora.substance.element;

import java.util.Map;
import java.util.Set;

import net.minecraft.util.RandomSource;

public final class MarkovNameGenerator {
    private MarkovNameGenerator() {
    }

    public static String generate(MarkovNames data, long seed, String key, Set<String> used) {
        for (int attempt = 0; attempt < 256; attempt++) {
            RandomSource random = RandomSource.create(salted(seed, key + ":" + attempt));
            String word = build(data, random, null);
            if (word != null && used.add(word)) {
                return word;
            }
        }
        for (int attempt = 0; attempt < 256; attempt++) {
            int length = 3 + (attempt % 10);
            RandomSource random = RandomSource.create(salted(seed, key + ":length:" + attempt));
            String word = build(data, random, length);
            if (word != null && used.add(word)) {
                return word;
            }
        }
        throw new IllegalStateException("name space exhausted");
    }

    private static String build(MarkovNames data, RandomSource random, Integer forcedLength) {
        String current = weighted(random, data.initialWeights());
        if (current == null) {
            return null;
        }
        int length = forcedLength == null ? 5 : forcedLength;
        if (forcedLength == null) {
            String picked = weighted(random, data.lengthWeights());
            if (picked != null) {
                length = parseInt(picked, 5);
            }
        }
        length = Math.max(3, Math.min(12, length));
        StringBuilder builder = new StringBuilder(current);
        for (int i = 1; i < length; i++) {
            Map<String, Integer> transitions = data.transitions().get(current);
            if (transitions == null || transitions.isEmpty()) {
                break;
            }
            current = weighted(random, transitions);
            if (current == null) {
                break;
            }
            builder.append(current);
        }
        return builder.toString();
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String weighted(RandomSource random, Map<String, Integer> weights) {
        if (weights.isEmpty()) {
            return null;
        }
        int total = 0;
        for (int value : weights.values()) {
            total += Math.max(0, value);
        }
        if (total <= 0) {
            return null;
        }
        int pick = random.nextInt(total);
        for (Map.Entry<String, Integer> entry : weights.entrySet()) {
            pick -= Math.max(0, entry.getValue());
            if (pick < 0) {
                return entry.getKey();
            }
        }
        return weights.keySet().iterator().next();
    }

    private static long salted(long seed, String key) {
        return seed ^ Long.rotateLeft(key.hashCode() * 0x9E3779B9L, 21);
    }
}
