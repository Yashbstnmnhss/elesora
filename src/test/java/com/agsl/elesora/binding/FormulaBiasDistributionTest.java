package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class FormulaBiasDistributionTest {
    private static final FormulaBias BIOLOGICAL = new FormulaBias(4, 0.3, 0.2, -0.1);
    private static final FormulaBias MINERAL = new FormulaBias(6, -0.1, -0.2, 0.15);

    private static ElementTable table() {
        return ElementTableGenerator.generate(1234L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    private record Sample(int kinds, double cohesion) {
    }

    private static List<Sample> solve(ElementTable table, FormulaBias bias) {
        List<Sample> samples = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            List<ElementCount> composition = CompositionSolver
                    .solve(table, "elesora:family_" + i, Map.of(), null, bias).orElseThrow();
            double cohesion = 0.0;
            double atoms = 0.0;
            for (ElementCount count : composition) {
                cohesion += table.at(count.elementIndex()).cohesion() * count.count();
                atoms += count.count();
            }
            samples.add(new Sample(composition.size(), atoms == 0 ? 0.0 : cohesion / atoms));
        }
        return List.copyOf(samples);
    }

    @Test
    void biologicalAndMineralDistributionsDiffer() {
        ElementTable table = table();
        List<Sample> biological = solve(table, BIOLOGICAL);
        List<Sample> mineral = solve(table, MINERAL);
        double bioKinds = biological.stream().mapToInt(Sample::kinds).average().orElse(0);
        double minKinds = mineral.stream().mapToInt(Sample::kinds).average().orElse(0);
        double bioCohesion = biological.stream().mapToDouble(Sample::cohesion).average().orElse(0);
        double minCohesion = mineral.stream().mapToDouble(Sample::cohesion).average().orElse(0);
        assertTrue(bioKinds >= minKinds,
                "hetero bias must prefer more element kinds (bio=" + bioKinds + " min=" + minKinds + ")");
        assertTrue(bioCohesion <= minCohesion,
                "chain bias must prefer lower cohesion (bio=" + bioCohesion + " min=" + minCohesion + ")");
    }

    @Test
    void sameSeedIsReproducible() {
        ElementTable table = table();
        assertEquals(solve(table, BIOLOGICAL), solve(table, BIOLOGICAL));
        assertEquals(solve(table, MINERAL), solve(table, MINERAL));
    }
}
