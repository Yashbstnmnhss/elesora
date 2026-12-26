package com.agsl.elesora.binding.trait;

import com.google.gson.JsonElement;
import com.agsl.elesora.binding.Predicates;
import com.agsl.elesora.binding.biology.BiologyTraitProjection;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import java.util.function.Predicate;

public final class TraitRules {
    private static volatile Map<ResourceLocation, TraitRuleSpec> rules = Map.of();

    private TraitRules() {
    }

    public static void set(List<TraitRuleSpec> specs) {
        var next = new TreeMap<ResourceLocation, TraitRuleSpec>();
        for (var spec : specs) {
            if (next.putIfAbsent(spec.id(), spec) != null) {
                throw new IllegalArgumentException(
                        "Duplicate trait rule: " + spec.id());
            }
        }
        rules = Collections.unmodifiableMap(next);
    }

    public static Map<ResourceLocation, TraitRuleSpec> all() {
        return rules;
    }

    public static TraitMath.Result resolve(ResourceLocation target) {
        var declared = resolve(when -> Predicates.test(when, target));
        var projected = BiologyTraitProjection.of(target, rules);
        var values = new TreeMap<>(declared.traits().values());
        var issues = new TreeMap<>(declared.issues());
        projected.values().forEach((key, value) -> {
            if (issues.containsKey(key)) {
                return;
            }
            var previous = values.putIfAbsent(key, value);
            if (previous != null && !previous.equals(value)) {
                values.remove(key);
                issues.put(key, TraitMath.Issue.INCOMPATIBLE);
            }
        });
        return new TraitMath.Result(new TraitSet(values), issues);
    }

    public static TraitMath.Result resolve(Predicate<JsonElement> matches) {
        var values = new TreeMap<ResourceLocation, TraitValue>();
        var issues = new TreeMap<ResourceLocation, TraitMath.Issue>();

        for (var spec : rules.values()) {
            var matched = spec.assignments().stream()
                    .filter(a -> matches.test(a.when()))
                    .map(TraitRuleSpec.Assignment::value)
                    .distinct()
                    .toList();

            if (matched.size() == 1) {
                values.put(spec.id(), matched.getFirst());
            } else if (matched.size() > 1) {
                issues.put(spec.id(), TraitMath.Issue.INCOMPATIBLE);
            }
        }

        return new TraitMath.Result(new TraitSet(values), issues);
    }
}