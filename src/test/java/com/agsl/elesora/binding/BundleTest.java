package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class BundleTest {
    @Test
    void normalizeSumsToOne() {
        Bundle bundle = Bundle.normalize(Map.of("rock", 3.0, "mineral", 1.0));
        assertEquals(0.75, bundle.fractionOf("rock"), 0.0001);
        assertEquals(0.25, bundle.fractionOf("mineral"), 0.0001);
        assertEquals(1.0, bundle.fractionOf("rock") + bundle.fractionOf("mineral"), 0.0001);
    }

    @Test
    void singleSubstanceIsDegenerateBundle() {
        Bundle bundle = Bundle.of("iron", 1.0);
        assertTrue(bundle.single());
        assertEquals("iron", bundle.dominant());
        assertEquals(1.0, bundle.fractionOf("iron"), 0.0001);
    }

    @Test
    void mergeAddsFractions() {
        Bundle ore = Bundle.of("metal", 0.7).scaled("host", 0.3);
        Bundle other = Bundle.of("metal", 1.0);
        Bundle merged = ore.merge(other, 0.5);
        assertEquals(1.0, merged.fractionOf("metal") + merged.fractionOf("host"), 0.0001);
        assertTrue(merged.fractionOf("metal") > 0.7);
    }

    @Test
    void massIsWeightedByFraction() {
        Bundle bundle = Bundle.normalize(Map.of("a", 1.0, "b", 3.0));
        double mass = bundle.mass(Map.of("a", 10.0, "b", 20.0));
        assertEquals(0.25 * 10.0 + 0.75 * 20.0, mass, 0.0001);
    }

    @Test
    void emptyBundleIsEmpty() {
        assertTrue(Bundle.normalize(Map.of()).fractions().isEmpty());
        assertEquals(0.0, Bundle.EMPTY.mass(Map.of("x", 10.0)), 0.0001);
    }

    @Test
    void partitionReducesFraction() {
        Bundle whole = Bundle.of("wood", 1.0);
        Bundle planks = whole.merge(whole, 0.25);
        assertEquals(1.0, planks.fractionOf("wood"), 0.0001);
        assertTrue(planks.single());
    }
}
