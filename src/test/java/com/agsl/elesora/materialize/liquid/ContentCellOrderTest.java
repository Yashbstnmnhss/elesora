package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentCellOrderTest {
    private static CompositionData species(String formula, int element, int count) {
        return new CompositionData(formula, List.of(new ElementCount(element, count)));
    }

    @Test
    void insertionOrderDoesNotLeakIntoIterationOrder() {
        CompositionData alpha = species("AA", 1, 2);
        CompositionData beta = species("BB", 0, 3);
        CompositionData gamma = species("CC", 2, 1);
        Map<CompositionData, Double> forward = new LinkedHashMap<>();
        forward.put(alpha, 1.0);
        forward.put(beta, 2.0);
        forward.put(gamma, 3.0);
        Map<CompositionData, Double> backward = new LinkedHashMap<>();
        backward.put(gamma, 3.0);
        backward.put(beta, 2.0);
        backward.put(alpha, 1.0);
        ContentCell first = new ContentCell(6.0, forward, 300.0);
        ContentCell second = new ContentCell(6.0, backward, 300.0);
        assertEquals(List.copyOf(first.moles().keySet()), List.copyOf(second.moles().keySet()),
                "species order must depend on identity, not insertion");
        assertEquals(List.of(alpha, beta, gamma), List.copyOf(first.moles().keySet()),
                "species must be ordered by formula");
        assertEquals(List.copyOf(first.moles().keySet()),
                List.copyOf(first.fractions().keySet()),
                "fractions must keep the same canonical order");
        assertTrue(first.moles().values().stream().allMatch(value -> value > 0.0));
    }

    @Test
    void zeroAndNegativeMolesAreDroppedDeterministically() {
        CompositionData alpha = species("AA", 1, 2);
        CompositionData beta = species("BB", 0, 3);
        Map<CompositionData, Double> raw = new LinkedHashMap<>();
        raw.put(alpha, 1.0);
        raw.put(beta, 0.0);
        ContentCell cell = new ContentCell(2.0, raw, 300.0);
        assertEquals(List.of(alpha), List.copyOf(cell.moles().keySet()));
    }
}
