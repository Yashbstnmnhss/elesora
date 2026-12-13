package com.agsl.elesora.binding.compile;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class ContainerConservationTest {
    @Test
    void mergeSumsElementCounts() {
        List<ElementCount> merged = BindingSolver.merge(
                List.of(new ElementCount(0, 2), new ElementCount(1, 1)),
                List.of(new ElementCount(2, 2)));
        assertEquals(3, merged.size());
        assertEquals(5, merged.stream().mapToInt(ElementCount::count).sum());
    }

    @Test
    void mergeAddsOverlappingElements() {
        List<ElementCount> merged = BindingSolver.merge(
                List.of(new ElementCount(0, 2)),
                List.of(new ElementCount(0, 3), new ElementCount(1, 1)));
        assertEquals(2, merged.size());
        assertEquals(5, merged.get(0).count());
        assertEquals(1, merged.get(1).count());
    }

    @Test
    void massIsAdditive() {
        ElementTable table = ElementTableGenerator.generate(123L,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        List<ElementCount> shell = List.of(new ElementCount(0, 2));
        List<ElementCount> content = List.of(new ElementCount(1, 2));
        double shellMass = CompositionSolver.mass(table, shell);
        double contentMass = CompositionSolver.mass(table, content);
        double merged = CompositionSolver.mass(table, BindingSolver.merge(shell, content));
        assertEquals(shellMass + contentMass, merged, 0.0001);
    }
}
