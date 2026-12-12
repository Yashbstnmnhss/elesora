package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.Conservation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.compound.ElementCount;

class ConservationTest {
    private static Map<Integer, Integer> counts(int... pairs) {
        Map<Integer, Integer> counts = new TreeMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            counts.put(pairs[i], pairs[i + 1]);
        }
        return counts;
    }

    private static int atoms(List<ElementCount> composition) {
        int total = 0;
        for (ElementCount count : composition) {
            total += count.count();
        }
        return total;
    }

    @Test
    void normaliseNeverInventsElements() {
        List<ElementCount> composition = Conservation.normalise(counts(1, 3, 4, 5));
        Set<Integer> support = new TreeSet<>();
        for (ElementCount count : composition) {
            support.add(count.elementIndex());
        }
        assertEquals(Set.of(1, 4), support);
    }

    @Test
    void normaliseCapsAtomBudget() {
        List<ElementCount> composition = Conservation.normalise(counts(0, 20, 1, 20, 2, 20));
        assertTrue(atoms(composition) <= 8);
        assertFalse(composition.isEmpty());
    }

    @Test
    void normaliseKeepsEveryElementPresent() {
        List<ElementCount> composition = Conservation.normalise(counts(2, 40, 7, 1));
        Set<Integer> support = new TreeSet<>();
        for (ElementCount count : composition) {
            support.add(count.elementIndex());
            assertTrue(count.count() >= 1);
        }
        assertEquals(Set.of(2, 7), support);
    }

    @Test
    void stationPriorMatchesEnvelopeNotRecipeIdentity() {
        assertEquals(Operators.COMBINE, Operators.prior("minecraft:crafting_shaped"));
        assertEquals(Operators.REACT, Operators.prior("minecraft:smelting"));
        assertEquals(Operators.RESHAPE, Operators.prior("minecraft:stonecutting"));
        assertEquals(Operators.REACT, Operators.prior("minecraft:blasting"));
    }

    @Test
    void referenceConservationHoldsForEveryDerivedSample() {
        List<List<ElementCount>> samples = new ArrayList<>();
        samples.add(Conservation.normalise(counts(0, 3, 1, 3, 2, 2)));
        samples.add(Conservation.normalise(counts(3, 8)));
        samples.add(Conservation.normalise(counts(0, 1, 1, 1, 2, 1, 3, 1, 4, 1)));
        for (List<ElementCount> sample : samples) {
            Set<Integer> support = new TreeSet<>();
            for (ElementCount count : sample) {
                support.add(count.elementIndex());
                assertTrue(count.count() > 0);
            }
            assertFalse(support.isEmpty());
        }
    }
}
