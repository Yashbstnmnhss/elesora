package com.agsl.elesora.element;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.util.RandomSource;

public final class ElementTableGenerator {
    private ElementTableGenerator() {
    }

    public static ElementTable generate(long seed, PeriodicLaw law, MarkovNames nameData) {
        List<Element> elements = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();
        Set<String> usedSymbols = new HashSet<>();
        int index = 0;

        for (int p = 0; p < law.rowLengths().size(); p++) {
            int length = law.rowLengths().get(p);
            if (law.rowJitter() > 0) {
                length += RandomSource.create(salted(seed, "row_length:" + p)).nextInt(law.rowJitter() * 2 + 1) - law.rowJitter();
            }
            length = Math.max(4, Math.min(20, length));

            for (int g = 0; g < length; g++) {
                int period = p + 1;
                int group = g + 1;
                int baseValence = law.valenceSequence().get(g % law.valenceSequence().size());
                RandomSource valenceRandom = RandomSource.create(salted(seed, "valence:" + index));
                int valence = baseValence;
                if (valenceRandom.nextDouble() > law.valenceMatchChance()) {
                    valence = clamp(baseValence + (valenceRandom.nextBoolean() ? 1 : -1), 0, 4);
                }

                double affinity = trend(law.affinity(), seed, "affinity", period, group);
                double cohesion = trend(law.cohesion(), seed, "cohesion", period, group);
                double reactivity = trend(law.reactivity(), seed, "reactivity", period, group);
                double energy = trend(law.energy(), seed, "energy", period, group);

                String name = MarkovNameGenerator.generate(nameData, seed, "element:" + index, usedNames);
                String symbol = symbol(name, usedSymbols);
                boolean anomalous = RandomSource.create(salted(seed, "anomaly:" + index)).nextDouble() < law.exceptionRate();

                List<String> tags = TagRegistry.sampleTags(seed, index, group, law);
                if (anomalous) {
                    boolean up = RandomSource.create(salted(seed, "anomaly_shift:" + index)).nextBoolean();
                    valence = clamp(valence + (up ? 1 : -1), 0, 4);
                }

                elements.add(new Element(index, period, group, symbol, name, valence,
                        affinity, cohesion, reactivity, energy, List.copyOf(tags), anomalous));
                index++;
            }
        }
        return new ElementTable(seed, List.copyOf(elements));
    }

    private static double trend(Trend trend, long seed, String key, int period, int group) {
        double phase = RandomSource.create(salted(seed, key + ":phase")).nextDouble() * Math.PI * 2.0;
        double jitter = (RandomSource.create(salted(seed, key + ":noise:" + period + ":" + group)).nextDouble() - 0.5) * 2.0 * trend.noise();
        double value = trend.base() + trend.perGroup() * group + trend.perPeriod() * period
                + trend.waveAmp() * Math.sin(Math.PI * 2.0 * group / 8.0 + phase) + jitter;
        return Math.round(value * 100.0) / 100.0;
    }

    private static String symbol(String name, Set<String> used) {
        String normalized = name.toLowerCase();
        String single = capitalize(normalized.substring(0, Math.min(1, normalized.length())));
        if (used.add(single)) {
            return single;
        }
        if (normalized.length() >= 2) {
            String pair = capitalize(normalized.substring(0, 2));
            if (used.add(pair)) {
                return pair;
            }
        }
        if (normalized.length() >= 3) {
            String split = capitalize("" + normalized.charAt(0) + normalized.charAt(2));
            if (used.add(split)) {
                return split;
            }
            String middle = capitalize("" + normalized.charAt(1) + normalized.charAt(2));
            if (used.add(middle)) {
                return middle;
            }
            String triple = capitalize(normalized.substring(0, 3));
            if (used.add(triple)) {
                return triple;
            }
        }
        for (char first = 'A'; first <= 'Z'; first++) {
            for (char second = 'A'; second <= 'Z'; second++) {
                String candidate = "" + first + second;
                if (used.add(candidate)) {
                    return candidate;
                }
            }
        }
        throw new IllegalStateException("symbol space exhausted");
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase() + value.substring(1).toLowerCase();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long salted(long seed, String key) {
        return seed ^ Long.rotateLeft(key.hashCode() * 0x9E3779B9L, 21);
    }
}
