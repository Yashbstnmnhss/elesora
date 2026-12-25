package com.agsl.elesora.binding.trait;

import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.agsl.elesora.binding.RecipeGraph;

public final class TraitPropagation {
    private TraitPropagation() {
    }

    public static TraitMath.Result recipe(
            ResourceLocation target,
            List<RecipeGraph.Edge> edges,
            Map<ResourceLocation, TraitSet> inputs,
            Map<ResourceLocation, TraitRuleSpec> rules) {
        var usable = edges.stream()
                .filter(edge -> target.equals(edge.output()) && !edge.selfReferential())
                .filter(edge -> edge.slots().stream().noneMatch(slot -> slot.candidates().contains(target)))
                .toList();
        var values = new TreeMap<ResourceLocation, TraitValue>();
        var issues = new TreeMap<ResourceLocation, TraitMath.Issue>();
        if (usable.isEmpty()) {
            return new TraitMath.Result(TraitSet.EMPTY, issues);
        }
        for (var spec : rules.values()) {
            if (spec.operation() != TraitMath.Operation.EQUAL
                    || usable.stream().anyMatch(edge -> !spec.recipeTypes().contains(edge.type()))) {
                continue;
            }
            var key = spec.id();
            var observed = new HashSet<TraitValue>();
            boolean missing = false;
            boolean invalid = false;
            for (var edge : usable) {
                if (edge.slots().isEmpty()) {
                    missing = true;
                }
                for (var slot : edge.slots()) {
                    if (slot.candidates().isEmpty() || slot.candidates().size() >= RecipeGraph.MAX_CANDIDATES) {
                        missing = true;
                    }
                    for (var candidate : slot.candidates()) {
                        var value = inputs.getOrDefault(candidate, TraitSet.EMPTY).values().get(key);
                        if (value == null) {
                            missing = true;
                        } else if (!spec.accepts(value)) {
                            invalid = true;
                        } else {
                            observed.add(value);
                        }
                    }
                }
            }
            if (invalid || observed.size() > 1) {
                issues.put(key, TraitMath.Issue.INCOMPATIBLE);
            } else if (observed.size() == 1) {
                if (missing) {
                    issues.put(key, TraitMath.Issue.MISSING_INPUT);
                } else {
                    values.put(key, observed.iterator().next());
                }
            }
        }
        return new TraitMath.Result(new TraitSet(values), issues);
    }

    public record Source(TraitSet traits, Set<ResourceLocation> differences, Set<ResourceLocation> required) {
        public Source {
            differences = Set.copyOf(differences);
            required = Set.copyOf(required);
        }
    }

    public static TraitMath.Result reconcile(TraitSet member, List<Source> sources, TraitMath.Result recipe) {
        var keys = new TreeSet<>(member.values().keySet());
        keys.addAll(recipe.traits().values().keySet());
        keys.addAll(recipe.issues().keySet());
        var required = new TreeSet<ResourceLocation>();
        for (var source : sources) {
            keys.addAll(source.traits().values().keySet());
            required.addAll(source.required());
        }
        keys.addAll(required);
        var values = new TreeMap<>(member.values());
        var issues = new TreeMap<ResourceLocation, TraitMath.Issue>();
        for (var key : keys) {
            var current = member.values().get(key);
            var inferred = recipe.traits().values().get(key);
            var constraints = sources.stream().filter(source -> !source.differences().contains(key)).toList();
            if (constraints.isEmpty()) {
                if (current == null) {
                    if (inferred != null) {
                        values.put(key, inferred);
                    }
                    if (recipe.issues().containsKey(key)) {
                        issues.put(key, recipe.issues().get(key));
                    }
                }
            } else {
                var observed = new HashSet<TraitValue>();
                boolean missing = false;
                for (var source : constraints) {
                    var candidate = source.traits().values().get(key);
                    if (candidate == null) {
                        missing = true;
                    } else {
                        observed.add(candidate);
                    }
                }
                if (observed.size() > 1 || observed.stream().anyMatch(value -> current != null && !current.equals(value)
                        || inferred != null && !inferred.equals(value))) {
                    issues.put(key, TraitMath.Issue.INCOMPATIBLE);
                } else if (missing) {
                    if (!observed.isEmpty() || current != null || inferred != null) {
                        issues.put(key, TraitMath.Issue.MISSING_INPUT);
                    }
                } else if (current == null && observed.size() == 1) {
                    values.put(key, observed.iterator().next());
                }
            }
            if (required.contains(key) && !values.containsKey(key)) {
                issues.putIfAbsent(key, TraitMath.Issue.MISSING_INPUT);
            }
        }
        return new TraitMath.Result(new TraitSet(values), issues);
    }

    public static TraitMath.Result exact(TraitSet base, TraitSet member,
            Set<ResourceLocation> differences,
            Set<ResourceLocation> required) {
        var keys = new TreeSet<>(base.values().keySet());
        keys.addAll(member.values().keySet());
        keys.addAll(required);
        var values = new TreeMap<>(member.values());
        var issues = new TreeMap<ResourceLocation, TraitMath.Issue>();
        for (var key : keys) {
            if (!differences.contains(key)) {
                var from = base.values().get(key);
                var to = member.values().get(key);
                if (from != null && to == null) {
                    values.put(key, from);
                } else if (to != null && !to.equals(from)) {
                    issues.put(key, TraitMath.Issue.INCOMPATIBLE);
                }
            }
            if (required.contains(key) && !values.containsKey(key)) {
                issues.putIfAbsent(key, TraitMath.Issue.MISSING_INPUT);
            }
        }
        return new TraitMath.Result(issues.isEmpty() ? new TraitSet(values) : member, issues);
    }
}
