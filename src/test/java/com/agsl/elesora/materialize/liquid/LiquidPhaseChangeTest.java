package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidPhaseChangeTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 3.0, 4, 2.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 5, 6.0, 6, 9.0, List.of(), false)));
    }

    @Test
    void evaporatesTheMostVolatileElement() {
        List<ElementCount> counts = List.of(new ElementCount(0, 4), new ElementCount(1, 4));
        LiquidPhaseChange.Result result = LiquidPhaseChange.evaporate(table(), counts, 0.5);
        assertEquals(2, result.evaporated());
        assertEquals(4, result.counts().get(0).count());
        assertEquals(2, result.counts().get(1).count());
    }

    @Test
    void keepsAtLeastOneAtom() {
        List<ElementCount> counts = List.of(new ElementCount(1, 1));
        LiquidPhaseChange.Result result = LiquidPhaseChange.evaporate(table(), counts, 0.9);
        assertEquals(0, result.evaporated());
        assertEquals(counts, result.counts());
    }

    @Test
    void differenceReturnsEvaporatedCounts() {
        List<ElementCount> before = List.of(new ElementCount(0, 4), new ElementCount(1, 4));
        List<ElementCount> after = List.of(new ElementCount(0, 4), new ElementCount(1, 2));
        List<ElementCount> vapor = LiquidPhaseChange.difference(before, after);
        assertEquals(1, vapor.size());
        assertEquals(1, vapor.getFirst().elementIndex());
        assertEquals(2, vapor.getFirst().count());
    }

    @Test
    void absorbCarriesFractionalRemainder() {
        List<ElementCount> liquid = List.of(new ElementCount(0, 2));
        List<ElementCount> vapor = List.of(new ElementCount(1, 1));
        LiquidPhaseChange.Materialized first = LiquidPhaseChange.absorb(liquid, vapor, 0.0, 0.4);
        assertEquals(0, first.units());
        assertEquals(0.4, first.pending(), 1.0e-9);
        assertEquals(liquid, first.counts());
        LiquidPhaseChange.Materialized second = LiquidPhaseChange.absorb(first.counts(), vapor,
                first.pending(), 0.4);
        assertEquals(0, second.units());
        assertEquals(0.8, second.pending(), 1.0e-9);
        LiquidPhaseChange.Materialized third = LiquidPhaseChange.absorb(second.counts(), vapor,
                second.pending(), 0.4);
        assertEquals(1, third.units());
        assertEquals(0.2, third.pending(), 1.0e-9);
        assertEquals(1, third.counts().get(1).count());
    }

    @Test
    void recomputedPropertiesDifferFromSource() {
        List<ElementCount> counts = List.of(new ElementCount(0, 4), new ElementCount(1, 4));
        LiquidProperties before = LiquidProperties.of(table(), counts);
        LiquidPhaseChange.Result result = LiquidPhaseChange.evaporate(table(), counts, 0.5);
        LiquidProperties after = LiquidProperties.of(table(), result.counts());
        assertTrue(after.viscosity() != before.viscosity()
                || after.density() != before.density());
    }
}
