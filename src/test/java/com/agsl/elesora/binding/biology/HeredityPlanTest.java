package com.agsl.elesora.binding.biology;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HeredityPlanTest {
    @Test
    void selectedAllelesComeFromTheirRespectiveParents() {
        var left = Map.of("x", new HeredityPlan.Alleles("a", "b"));
        var right = Map.of("x", new HeredityPlan.Alleles("c", "d"));
        for (int first = 0; first < 2; first++) {
            for (int second = 0; second < 2; second++) {
                var result = HeredityPlan.recombine(left, right,
                        Map.of("x", new HeredityPlan.Selection(first, second))).orElseThrow();
                assertEquals(new HeredityPlan.Alleles(first == 0 ? "a" : "b", second == 0 ? "c" : "d"),
                        result.loci().get("x"));
            }
        }
    }

    @Test
    void inputOrderDoesNotChangeResultAndResultDoesNotAliasInputs() {
        var left = new LinkedHashMap<String, HeredityPlan.Alleles>();
        left.put("z", new HeredityPlan.Alleles("a", "b"));
        left.put("a", new HeredityPlan.Alleles("c", "d"));
        var right = Map.of("a", new HeredityPlan.Alleles("e", "f"),
                "z", new HeredityPlan.Alleles("g", "h"));
        var choices = Map.of("a", new HeredityPlan.Selection(0, 1),
                "z", new HeredityPlan.Selection(1, 0));
        var result = HeredityPlan.recombine(left, right, choices).orElseThrow();
        var reversed = new LinkedHashMap<String, HeredityPlan.Alleles>();
        reversed.put("a", left.get("a"));
        reversed.put("z", left.get("z"));
        assertEquals(result, HeredityPlan.recombine(reversed, right, choices).orElseThrow());
        assertEquals("a", result.loci().firstKey());
        left.clear();
        assertEquals(2, result.loci().size());
        assertThrows(UnsupportedOperationException.class, () -> result.loci().clear());
    }

    @Test
    void rejectsMissingExtraOrInvalidChoicesWithoutPartialResult() {
        var parent = Map.of("x", new HeredityPlan.Alleles("a", "b"));
        assertTrue(HeredityPlan.recombine(parent, parent, Map.of()).isEmpty());
        assertTrue(HeredityPlan.recombine(parent, Map.of(), Map.of()).isEmpty());
        assertTrue(HeredityPlan.recombine(parent, parent, Map.of("x", new HeredityPlan.Selection(2, 0))).isEmpty());
        assertTrue(HeredityPlan.recombine(parent, parent, Map.of("x", new HeredityPlan.Selection(0, -1))).isEmpty());
        assertTrue(HeredityPlan.recombine(null, parent, Map.of()).isEmpty());
        assertTrue(HeredityPlan.recombine(Map.of(), Map.of(), Map.of()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new HeredityPlan.Alleles("", "b"));
    }
}
