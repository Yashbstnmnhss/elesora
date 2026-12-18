package com.agsl.elesora.materialize;

import com.agsl.elesora.substance.compound.SpeciesIdentity;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public final class InventoryTransfer {
    public record Plan(Map<SpeciesIdentity, Double> source, Map<SpeciesIdentity, Double> target,
                       Map<SpeciesIdentity, Double> moved) {
        public Plan {
            source = Collections.unmodifiableMap(new LinkedHashMap<>(source));
            target = Collections.unmodifiableMap(new LinkedHashMap<>(target));
            moved = Collections.unmodifiableMap(new LinkedHashMap<>(moved));
        }
    }

    private InventoryTransfer() {
    }

    public static Optional<Plan> plan(Map<SpeciesIdentity, Double> source,
                                      Map<SpeciesIdentity, Double> target,
                                      Map<SpeciesIdentity, Double> requested) {
        if (!valid(source) || !valid(target) || !valid(requested) || requested.isEmpty()) {
            return Optional.empty();
        }
        var remaining = ordered(source);
        var received = ordered(target);
        var moved = ordered(Map.of());
        for (var entry : ordered(requested).entrySet()) {
            var identity = entry.getKey();
            double before = source.getOrDefault(identity, 0.0);
            double targetBefore = target.getOrDefault(identity, 0.0);
            double amount = entry.getValue();
            if (!(amount > 0.0) || amount > before) {
                return Optional.empty();
            }
            double after = before - amount;
            double targetAfter = targetBefore + amount;
            double debited = before - after;
            double credited = targetAfter - targetBefore;
            if (!Double.isFinite(targetAfter) || debited <= 0.0 || credited <= 0.0
                    || Math.abs(debited - amount) > amount * 1.0e-9
                    || Math.abs(credited - amount) > amount * 1.0e-9) {
                return Optional.empty();
            }
            if (after == 0.0) {
                remaining.remove(identity);
            } else {
                remaining.put(identity, after);
            }
            received.put(identity, targetAfter);
            moved.put(identity, amount);
        }
        return Optional.of(new Plan(remaining, received, moved));
    }

    private static boolean valid(Map<SpeciesIdentity, Double> values) {
        return values != null && values.entrySet().stream().allMatch(entry -> entry.getKey() != null
                && entry.getValue() != null && Double.isFinite(entry.getValue()) && entry.getValue() >= 0.0);
    }

    private static TreeMap<SpeciesIdentity, Double> ordered(Map<SpeciesIdentity, Double> source) {
        var result = new TreeMap<SpeciesIdentity, Double>(Comparator.comparing(SpeciesIdentity::key));
        result.putAll(source);
        return result;
    }
}
