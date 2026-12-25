package com.agsl.elesora.binding.trait;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TraitMathTest {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }

    private static TraitMath.WeightedValue weighted(TraitValue value, double weight) {
        return new TraitMath.WeightedValue(value, weight);
    }

    @Test
    void equalOnlyCombinesIdenticalValues() {
        var oak = new TraitValue.Symbol(id("oak"));
        var birch = new TraitValue.Symbol(id("birch"));
        assertEquals(oak, TraitMath.combine(TraitMath.Operation.EQUAL,
                List.of(weighted(oak, 1), weighted(oak, 3))).orElseThrow());
        assertTrue(TraitMath.combine(TraitMath.Operation.EQUAL,
                List.of(weighted(oak, 1), weighted(birch, 3))).isEmpty());
        assertTrue(TraitMath.combine(TraitMath.Operation.EQUAL, List.of()).isEmpty());
    }

    @Test
    void scalarMeanRespectsWeightsAndOrder() {
        var a = weighted(new TraitValue.Scalar(2), 1);
        var b = weighted(new TraitValue.Scalar(8), 3);
        var forward = TraitMath.combine(TraitMath.Operation.WEIGHTED_MEAN, List.of(a, b));
        var reverse = TraitMath.combine(TraitMath.Operation.WEIGHTED_MEAN, List.of(b, a));
        assertEquals(forward, reverse);
        assertEquals(6.5, ((TraitValue.Scalar) forward.orElseThrow()).value(), 1e-12);
        var huge = TraitMath.combine(TraitMath.Operation.WEIGHTED_MEAN, List.of(
                weighted(new TraitValue.Scalar(2), Double.MAX_VALUE),
                weighted(new TraitValue.Scalar(4), Double.MAX_VALUE))).orElseThrow();
        assertEquals(3.0, ((TraitValue.Scalar) huge).value(), 1e-12);
    }

    @Test
    void vectorMeanOperatesComponentByComponent() {
        var red = new TraitValue.Vector(List.of(1.0, 0.0, 0.0));
        var blue = new TraitValue.Vector(List.of(0.0, 0.0, 1.0));
        var mixed = TraitMath.combine(TraitMath.Operation.WEIGHTED_MEAN,
                List.of(weighted(red, 1), weighted(blue, 3))).orElseThrow();
        assertEquals(new TraitValue.Vector(List.of(0.25, 0.0, 0.75)), mixed);
        assertTrue(TraitMath.combine(TraitMath.Operation.WEIGHTED_MEAN, List.of(
                weighted(red, 1), weighted(new TraitValue.Vector(List.of(1.0)), 1))).isEmpty());
        assertTrue(TraitMath.combine(TraitMath.Operation.WEIGHTED_MEAN, List.of(
                weighted(red, 1), weighted(new TraitValue.Scalar(1), 1))).isEmpty());
        assertTrue(TraitMath.combine(TraitMath.Operation.WEIGHTED_MEAN, List.of(
                weighted(new TraitValue.Symbol(id("oak")), 1))).isEmpty());
    }

    @Test
    void mixDoesNotSilentlyDropMissingRulesOrInputsOrConflicts() {
        var mean = id("mean");
        var conflict = id("conflict");
        var missing = id("missing");
        var noRule = id("no_rule");
        var a = new TraitSet(Map.of(
                mean, new TraitValue.Scalar(2),
                conflict, new TraitValue.Symbol(id("oak")),
                missing, new TraitValue.Scalar(1),
                noRule, new TraitValue.Scalar(1)));
        var b = new TraitSet(Map.of(
                mean, new TraitValue.Scalar(8),
                conflict, new TraitValue.Symbol(id("birch")),
                noRule, new TraitValue.Scalar(1)));
        var rules = Map.of(mean, TraitMath.Operation.WEIGHTED_MEAN,
                conflict, TraitMath.Operation.EQUAL,
                missing, TraitMath.Operation.EQUAL);
        var inputs = List.of(new TraitMath.Input(a, 1), new TraitMath.Input(b, 3));
        var result = TraitMath.mix(inputs, rules);
        assertEquals(new TraitSet(Map.of(mean, new TraitValue.Scalar(6.5))), result.traits());
        assertEquals(Map.of(conflict, TraitMath.Issue.INCOMPATIBLE,
                missing, TraitMath.Issue.MISSING_INPUT,
                noRule, TraitMath.Issue.MISSING_RULE), result.issues());
        assertEquals(result, TraitMath.mix(inputs.reversed(), rules));
        assertThrows(UnsupportedOperationException.class,
                () -> result.issues().put(id("bad"), TraitMath.Issue.INCOMPATIBLE));
    }

    @Test
    void invalidWeightsAreRejected() {
        var value = new TraitValue.Scalar(1);
        for (double weight : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> weighted(value, weight));
            assertThrows(IllegalArgumentException.class, () -> new TraitMath.Input(TraitSet.EMPTY, weight));
        }
    }
}
