package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
        double shellMass = CompositionSolver.molarMass(table, shell);
        double contentMass = CompositionSolver.molarMass(table, content);
        double merged = CompositionSolver.molarMass(table, BindingSolver.merge(shell, content));
        assertEquals(shellMass + contentMass, merged, 0.0001);
    }
}
