package com.agsl.elesora.binding.trait;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.ResourceLocation;
import java.util.*;

public record TraitRuleSpec(
        ResourceLocation id,
        Kind kind,
        int vectorSize,
        TraitMath.Operation operation,
        WeightBasis weightBasis,
        List<Assignment> assignments,
        Double componentMin,
        Double componentMax,
        Set<String> recipeTypes) {

    public TraitRuleSpec(ResourceLocation id, Kind kind, int vectorSize, TraitMath.Operation operation,
            WeightBasis weightBasis, List<Assignment> assignments) {
        this(id, kind, vectorSize, operation, weightBasis, assignments, null, null, Set.of());
    }

    public static DataResult<TraitRuleSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();

            var id = ResourceLocation.parse(
                    object.get("id").getAsString());

            var kind = Kind.valueOf(
                    object.get("kind").getAsString()
                            .toUpperCase(Locale.ROOT));

            var op = TraitMath.Operation.valueOf(
                    object.get("operation").getAsString()
                            .toUpperCase(Locale.ROOT));

            var basis = WeightBasis.valueOf(
                    object.get("weight_basis").getAsString()
                            .toUpperCase(Locale.ROOT));

            int size = object.has("vector_size")
                    ? object.get("vector_size").getAsInt()
                    : 0;

            var assignments = new ArrayList<Assignment>();
            if (object.has("assignments")) {
                for (var row : object.getAsJsonArray("assignments")) {
                    var entry = row.getAsJsonObject();
                    var when = entry.get("when");

                    if (when == null || when.isJsonNull()
                            || !(when.isJsonObject() || when.isJsonArray())) {
                        throw new IllegalArgumentException("Missing predicate");
                    }

                    var value = TraitValue.CODEC.parse(
                            JsonOps.INSTANCE, entry.get("value"))
                            .getOrThrow();

                    assignments.add(new Assignment(
                            when.deepCopy(), value));
                }
            }

            Double min = object.has("component_min") ? object.get("component_min").getAsDouble() : null;
            Double max = object.has("component_max") ? object.get("component_max").getAsDouble() : null;
            var recipeTypes = new TreeSet<String>();
            if (object.has("recipe_types")) {
                for (var type : object.getAsJsonArray("recipe_types")) {
                    recipeTypes.add(ResourceLocation.parse(type.getAsString()).toString());
                }
            }

            return DataResult.success(new TraitRuleSpec(
                    id, kind, size, op, basis, assignments, min, max, recipeTypes));

        } catch (RuntimeException error) {
            return DataResult.error(
                    () -> "bad trait rule: " + error.getMessage());
        }
    }

    public enum Kind {
        SYMBOL, SCALAR, VECTOR
    }

    public enum WeightBasis {
        NONE, MASS, MOLES, COUNT
    }

    public record Assignment(
            JsonElement when, TraitValue value) {
    }

    public TraitRuleSpec {
        assignments = List.copyOf(assignments);
        recipeTypes = Set.copyOf(recipeTypes);

        if (kind == Kind.VECTOR && vectorSize <= 0) {
            throw new IllegalArgumentException("Invalid vector size");
        }

        if (operation == TraitMath.Operation.WEIGHTED_MEAN
                && (kind == Kind.SYMBOL || weightBasis == WeightBasis.NONE)) {
            throw new IllegalArgumentException("Invalid mean rule");
        }

        if ((componentMin != null && !Double.isFinite(componentMin))
                || (componentMax != null && !Double.isFinite(componentMax))
                || (componentMin != null && componentMax != null && componentMin > componentMax)
                || (kind == Kind.SYMBOL && (componentMin != null || componentMax != null))) {
            throw new IllegalArgumentException("Invalid component bounds");
        }
        for (var assignment : assignments) {
            if (!accepts(kind, vectorSize, assignment.value(), componentMin, componentMax)) {
                throw new IllegalArgumentException("Invalid assignment value");
            }
        }
    }

    public boolean accepts(TraitValue value) {
        return accepts(kind, vectorSize, value, componentMin, componentMax);
    }

    private static boolean accepts(Kind kind, int size, TraitValue value, Double min, Double max) {
        return switch (kind) {
            case SYMBOL -> value instanceof TraitValue.Symbol;
            case SCALAR -> value instanceof TraitValue.Scalar scalar && within(scalar.value(), min, max);
            case VECTOR -> value instanceof TraitValue.Vector v
                    && v.values().size() == size
                    && v.values().stream().allMatch(component -> within(component, min, max));
        };
    }

    private static boolean within(double value, Double min, Double max) {
        return (min == null || value >= min) && (max == null || value <= max);
    }
}
