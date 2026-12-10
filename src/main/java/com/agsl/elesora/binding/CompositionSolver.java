package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.agsl.elesora.compound.CompoundGenerator;
import com.agsl.elesora.compound.ElementCount;
import com.agsl.elesora.element.Element;
import com.agsl.elesora.element.ElementTable;

public final class CompositionSolver {
    private static final int MAX_ATOMS = 4;
    private static final Map<String, Optional<List<ElementCount>>> CACHE = new ConcurrentHashMap<>();
    private static final Map<Long, List<List<ElementCount>>> CANDIDATES = new ConcurrentHashMap<>();

    private CompositionSolver() {
    }

    public static Optional<List<ElementCount>> solve(ElementTable table, String familyKey) {
        return solve(table, familyKey, Map.of());
    }

    public static Optional<List<ElementCount>> solve(ElementTable table, String familyKey,
                                                     Map<String, Double> targets) {
        if (table == null || table.elements().isEmpty()) {
            return Optional.empty();
        }
        String key = table.seed() + ":" + familyKey + ":" + targets.hashCode();
        return CACHE.computeIfAbsent(key, ignored -> Optional.ofNullable(pick(table, familyKey, targets)));
    }

    public static void clear() {
        CACHE.clear();
        CANDIDATES.clear();
    }

    public static String formula(ElementTable table, List<ElementCount> composition) {
        if (composition == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (ElementCount entry : composition) {
            builder.append(table.at(entry.elementIndex()).symbol());
            if (entry.count() > 1) {
                builder.append(entry.count());
            }
        }
        return builder.toString();
    }

    public static double mass(ElementTable table, List<ElementCount> composition) {
        if (composition == null) {
            return 0.0;
        }
        double total = 0.0;
        for (ElementCount entry : composition) {
            Element element = table.at(entry.elementIndex());
            total += entry.count() * (10.0 + element.cohesion() * 2.0);
        }
        return Math.round(total * 100.0) / 100.0;
    }

    public static double mean(ElementTable table, List<ElementCount> composition, String axis) {
        if (composition == null) {
            return 0.0;
        }
        double total = 0.0;
        double atoms = 0.0;
        for (ElementCount entry : composition) {
            Element element = table.at(entry.elementIndex());
            total += value(element, axis) * entry.count();
            atoms += entry.count();
        }
        return atoms == 0.0 ? 0.0 : total / atoms;
    }

    private static double value(Element element, String axis) {
        return switch (axis.toLowerCase(Locale.ROOT)) {
            case "cohesion" -> element.cohesion();
            case "reactivity" -> element.reactivity();
            case "energy" -> element.energy();
            case "affinity" -> element.affinity();
            case "valence" -> element.valence();
            default -> 0.0;
        };
    }

    private static List<ElementCount> pick(ElementTable table, String familyKey, Map<String, Double> targets) {
        List<List<ElementCount>> candidates = candidates(table);
        List<ElementCount> best = null;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < candidates.size(); i++) {
            List<ElementCount> candidate = candidates.get(i);
            if (!CompoundGenerator.validComposition(table, candidate)) {
                continue;
            }
            double score = score(table, candidate, targets) + jitter(familyKey, i);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best == null ? null : List.copyOf(best);
    }

    private static double score(ElementTable table, List<ElementCount> composition, Map<String, Double> targets) {
        if (targets.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (Map.Entry<String, Double> target : targets.entrySet()) {
            total += Math.abs(mean(table, composition, target.getKey()) - target.getValue());
        }
        return total;
    }

    private static double jitter(String familyKey, int index) {
        long hash = familyKey.hashCode() * 0x9E3779B97F4A7C15L + index * 0xC2B2AE3D27D4EB4FL;
        hash ^= hash >>> 33;
        return Math.floorMod(hash, 1000) * 1.0e-6;
    }

    private static List<List<ElementCount>> candidates(ElementTable table) {
        return CANDIDATES.computeIfAbsent(table.seed(), seed -> buildCandidates(table));
    }

    private static List<List<ElementCount>> buildCandidates(ElementTable table) {
        int count = table.elements().size();
        List<List<ElementCount>> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            for (int atoms = 1; atoms <= MAX_ATOMS; atoms++) {
                result.add(List.of(new ElementCount(i, atoms)));
            }
        }
        for (int i = 0; i < count; i++) {
            for (int j = i + 1; j < count; j++) {
                for (int a = 1; a <= 3; a++) {
                    for (int b = 1; b <= 3; b++) {
                        if (a + b <= MAX_ATOMS) {
                            result.add(List.of(new ElementCount(i, a), new ElementCount(j, b)));
                        }
                    }
                }
            }
        }
        return List.copyOf(result);
    }
}
