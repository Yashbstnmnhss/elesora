package com.agsl.elesora.binding.biology;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BreedingEventPlanTest {
    private static final UUID EVENT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final BreedingEventPlan.Context CONTEXT =
            new BreedingEventPlan.Context(1, -9, 3, EVENT, FIRST, SECOND, 2);

    @Test
    void fixedVersionProducesStableGoldenChoicesAcrossMapOrders() {
        var first = new LinkedHashMap<String, HeredityPlan.Alleles>();
        first.put("z", new HeredityPlan.Alleles("e", "f"));
        first.put("x", new HeredityPlan.Alleles("a", "b"));
        var second = Map.of("x", new HeredityPlan.Alleles("c", "d"),
                "z", new HeredityPlan.Alleles("g", "h"));
        var result = BreedingEventPlan.plan(CONTEXT, first, second, 2, 32).orElseThrow();
        assertEquals(Map.of("x", new HeredityPlan.Selection(1, 0),
                "z", new HeredityPlan.Selection(1, 1)), result.choices());
        assertEquals(Map.of("x", new HeredityPlan.Alleles("b", "c"),
                "z", new HeredityPlan.Alleles("f", "h")), result.offspring().loci());
        var reordered = new LinkedHashMap<String, HeredityPlan.Alleles>();
        reordered.put("x", first.get("x"));
        reordered.put("z", first.get("z"));
        assertEquals(result, BreedingEventPlan.plan(CONTEXT, reordered, second, 2, 32).orElseThrow());
        first.clear();
        assertEquals(2, result.offspring().loci().size());
        assertEquals(new HeredityPlan.Alleles("a", "b"), result.firstSnapshot().get("x"));
        assertThrows(UnsupportedOperationException.class, () -> result.choices().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.firstSnapshot().clear());
    }

    @Test
    void rejectsUnsupportedContextAndConflictingSelfing() {
        var one = Map.of("x", new HeredityPlan.Alleles("a", "b"));
        var other = Map.of("x", new HeredityPlan.Alleles("a", "c"));
        assertTrue(BreedingEventPlan.plan(new BreedingEventPlan.Context(2, -9, 3, EVENT, FIRST, SECOND, 2),
                one, other, 2, 32).isEmpty());
        assertTrue(BreedingEventPlan.plan(new BreedingEventPlan.Context(1, -9, 3, EVENT, FIRST, SECOND, -1),
                one, other, 2, 32).isEmpty());
        var self = new BreedingEventPlan.Context(1, -9, 3, EVENT, FIRST, FIRST, 0);
        assertTrue(BreedingEventPlan.plan(self, one, other, 2, 32).isEmpty());
        assertTrue(BreedingEventPlan.plan(self, one, one, 2, 32).isPresent());
        assertTrue(BreedingEventPlan.plan(CONTEXT, one, Map.of(), 2, 32).isEmpty());
        assertTrue(BreedingEventPlan.plan(CONTEXT, one, other, 0, 32).isEmpty());
    }

    @Test
    void respectsUtf8AndLocusBudgetsWithoutPartialCandidates() {
        var first = Map.of("穗", new HeredityPlan.Alleles("a", "b"));
        var second = Map.of("穗", new HeredityPlan.Alleles("c", "d"));
        assertTrue(BreedingEventPlan.plan(CONTEXT, first, second, 1, 6).isEmpty());
        assertTrue(BreedingEventPlan.plan(CONTEXT, first, second, 1, 7).isPresent());
        var invalid = Map.of("\ud800", new HeredityPlan.Alleles("a", "b"));
        assertTrue(BreedingEventPlan.plan(CONTEXT, invalid, invalid, 1, 32).isEmpty());
    }

    @Test
    void sameResultDoesNotEraseDistinctEventIdentity() {
        var one = Map.of("x", new HeredityPlan.Alleles("a", "a"));
        var other = Map.of("x", new HeredityPlan.Alleles("b", "b"));
        var next = new BreedingEventPlan.Context(1, -9, 3, new UUID(0, 4), FIRST, SECOND, 2);
        var first = BreedingEventPlan.plan(CONTEXT, one, other, 1, 32).orElseThrow();
        var second = BreedingEventPlan.plan(next, one, other, 1, 32).orElseThrow();
        assertEquals(first.offspring(), second.offspring());
        assertNotEquals(first.context().event(), second.context().event());
        assertNotEquals(first, second);
    }

    @Test
    void parentRolesRemainOrderedEvenWhenBothAllelesAreIdentical() {
        var a = Map.of("x", new HeredityPlan.Alleles("a", "a"));
        var b = Map.of("x", new HeredityPlan.Alleles("b", "b"));
        var swapped = new BreedingEventPlan.Context(1, -9, 3, EVENT, SECOND, FIRST, 2);
        var forward = BreedingEventPlan.plan(CONTEXT, a, b, 1, 32).orElseThrow();
        var reverse = BreedingEventPlan.plan(swapped, b, a, 1, 32).orElseThrow();
        assertEquals(new HeredityPlan.Alleles("a", "b"), forward.offspring().loci().get("x"));
        assertEquals(new HeredityPlan.Alleles("b", "a"), reverse.offspring().loci().get("x"));
    }
}
