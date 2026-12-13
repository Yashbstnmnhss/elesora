package com.agsl.elesora.binding;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BundleMergeTest {
    @Test
    void mergesTwoSubstances() {
        Bundle merged = BundleMerge.merge(List.of(
                Bundle.of("wood", 1.0),
                Bundle.of("iron", 1.0)));
        assertEquals(0.5, merged.fractionOf("wood"), 0.0001);
        assertEquals(0.5, merged.fractionOf("iron"), 0.0001);
    }

    @Test
    void mergeNormalizesSameness() {
        Bundle merged = BundleMerge.merge(List.of(
                Bundle.of("wood", 1.0),
                Bundle.of("wood", 1.0)));
        assertEquals(1.0, merged.fractionOf("wood"), 0.0001);
        assertTrue(merged.single());
    }

    @Test
    void mixtureOfMixturesStaysProportional() {
        Bundle ore = Bundle.of("metal", 0.7).scaled("rock", 0.3);
        Bundle binder = Bundle.of("clay", 1.0);
        Bundle merged = BundleMerge.merge(List.of(ore, binder));
        assertEquals(0.35, merged.fractionOf("metal"), 0.0001);
        assertEquals(0.15, merged.fractionOf("rock"), 0.0001);
        assertEquals(0.5, merged.fractionOf("clay"), 0.0001);
    }

    @Test
    void weightedMergeRespectsWeights() {
        Bundle merged = BundleMerge.weighted(
                List.of(Bundle.of("a", 1.0), Bundle.of("b", 1.0)),
                List.of(3.0, 1.0));
        assertEquals(0.75, merged.fractionOf("a"), 0.0001);
        assertEquals(0.25, merged.fractionOf("b"), 0.0001);
    }

    @Test
    void emptyInputsGiveEmptyBundle() {
        assertTrue(BundleMerge.merge(List.of()).fractions().isEmpty());
    }
}
