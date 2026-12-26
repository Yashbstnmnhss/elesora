package com.agsl.elesora.binding.trait;

import java.util.*;
import java.util.function.ToDoubleFunction;

import net.minecraft.resources.ResourceLocation;

public final class TraitMath {
    private TraitMath() {
    }

    public enum Operation {
        EQUAL,
        WEIGHTED_MEAN
    }

    public record WeightedValue(TraitValue value, double weight) {
        public WeightedValue {
            Objects.requireNonNull(value);
            if (!Double.isFinite(weight) || weight <= 0.0) {
                throw new IllegalArgumentException("Invalid weight");
            }
        }
    }

    public static Optional<TraitValue> combine(
            Operation op, List<WeightedValue> inputs) {

        if (inputs.isEmpty()) {
            return Optional.empty();
        }

        var ordered = inputs.stream()
                .sorted(Comparator
                        .comparing((WeightedValue v) -> v.value().key())
                        .thenComparingDouble(WeightedValue::weight))
                .toList();

        var first = ordered.getFirst().value();

        return switch (op) {
            case EQUAL -> ordered.stream()
                    .allMatch(v -> first.equals(v.value()))
                            ? Optional.of(first)
                            : Optional.empty();
            case WEIGHTED_MEAN -> mean(ordered);
        };
    }

    private static Optional<TraitValue> mean(
            List<WeightedValue> inputs) {

        double scale = inputs.stream()
                .mapToDouble(WeightedValue::weight)
                .max().orElseThrow();

        double total = inputs.stream()
                .mapToDouble(v -> v.weight() / scale)
                .sum();

        var first = inputs.getFirst().value();

        if (first instanceof TraitValue.Scalar) {
            if (!inputs.stream().allMatch(
                    v -> v.value() instanceof TraitValue.Scalar)) {
                return Optional.empty();
            }

            double value = weighted(inputs, scale, total,
                    v -> ((TraitValue.Scalar) v).value());

            return Double.isFinite(value)
                    ? Optional.of(new TraitValue.Scalar(value))
                    : Optional.empty();
        }

        if (first instanceof TraitValue.Vector vector) {
            int size = vector.values().size();

            if (!inputs.stream().allMatch(v -> v.value() instanceof TraitValue.Vector other
                    && other.values().size() == size)) {
                return Optional.empty();
            }

            var result = new ArrayList<Double>(size);
            for (int i = 0; i < size; i++) {
                int index = i;
                double value = weighted(inputs, scale, total,
                        v -> ((TraitValue.Vector) v).values().get(index));

                if (!Double.isFinite(value)) {
                    return Optional.empty();
                }
                result.add(value);
            }

            return Optional.of(new TraitValue.Vector(result));
        }

        return Optional.empty();
    }

    private static double weighted(
            List<WeightedValue> inputs, double scale, double total,
            ToDoubleFunction<TraitValue> component) {
        double result = 0.0;
        for (var input : inputs) {
            result += component.applyAsDouble(input.value())
                    * (input.weight() / scale / total);
        }
        return result;
    }

    public record Input(TraitSet traits, double weight) {
        public Input {
            Objects.requireNonNull(traits);
            if (!Double.isFinite(weight) || weight <= 0.0) {
                throw new IllegalArgumentException("Invalid weight");
            }
        }
    }

    public enum Issue {
        MISSING_RULE,
        MISSING_INPUT,
        MISSING_WEIGHT,
        INCOMPATIBLE,
        UNPROPAGATED
    }

    public record Result(
            TraitSet traits,
            Map<ResourceLocation, Issue> issues) {
        public Result {
            issues = Collections.unmodifiableMap(new TreeMap<>(issues));
        }
    }

    public record Component(TraitSet traits, Map<TraitRuleSpec.WeightBasis, Double> amounts) {
        public Component {
            Objects.requireNonNull(traits);
            amounts = Map.copyOf(amounts);
            amounts.forEach((basis, amount) -> {
                if (basis == TraitRuleSpec.WeightBasis.NONE || !Double.isFinite(amount) || amount <= 0.0) {
                    throw new IllegalArgumentException("Invalid mixture amount");
                }
            });
        }
    }

    public static Result mixByBasis(List<Component> inputs, Map<ResourceLocation, TraitRuleSpec> rules) {
        var keys = new TreeSet<ResourceLocation>();
        inputs.forEach(input -> keys.addAll(input.traits().values().keySet()));
        var values = new TreeMap<ResourceLocation, TraitValue>();
        var issues = new TreeMap<ResourceLocation, Issue>();
        for (var key : keys) {
            var spec = rules.get(key);
            if (spec == null) {
                issues.put(key, Issue.MISSING_RULE);
                continue;
            }
            var weighted = new ArrayList<WeightedValue>();
            boolean missing = false;
            boolean invalid = false;
            boolean missingWeight = false;
            for (var input : inputs) {
                var value = input.traits().values().get(key);
                if (value == null) {
                    missing = true;
                    continue;
                }
                if (!spec.accepts(value)) {
                    invalid = true;
                    continue;
                }
                Double amount = spec.operation() == Operation.EQUAL ? Double.valueOf(1.0) : input.amounts().get(spec.weightBasis());
                if (amount == null) {
                    missingWeight = true;
                    continue;
                }
                weighted.add(new WeightedValue(value, amount));
            }
            if (invalid || missing || missingWeight) {
                issues.put(key, invalid ? Issue.INCOMPATIBLE : missing ? Issue.MISSING_INPUT : Issue.MISSING_WEIGHT);
                continue;
            }
            var result = combine(spec.operation(), weighted).filter(spec::accepts);
            if (result.isPresent()) {
                values.put(key, result.get());
            } else {
                issues.put(key, Issue.INCOMPATIBLE);
            }
        }
        return new Result(new TraitSet(values), issues);
    }

    public static Result mix(
            List<Input> inputs,
            Map<ResourceLocation, Operation> rules) {

        var keys = new TreeSet<ResourceLocation>();
        for (var input : inputs) {
            keys.addAll(input.traits().values().keySet());
        }

        var result = new TreeMap<ResourceLocation, TraitValue>();
        var issues = new TreeMap<ResourceLocation, Issue>();

        for (var key : keys) {
            var operation = rules.get(key);
            if (operation == null) {
                issues.put(key, Issue.MISSING_RULE);
                continue;
            }

            var values = new ArrayList<WeightedValue>();
            for (var input : inputs) {
                var value = input.traits().values().get(key);
                if (value != null) {
                    values.add(new WeightedValue(value, input.weight()));
                }
            }

            if (values.size() != inputs.size()) {
                issues.put(key, Issue.MISSING_INPUT);
                continue;
            }

            var mixed = combine(operation, values);
            if (mixed.isPresent()) {
                result.put(key, mixed.get());
            } else {
                issues.put(key, Issue.INCOMPATIBLE);
            }
        }

        return new Result(new TraitSet(result), issues);
    }
}