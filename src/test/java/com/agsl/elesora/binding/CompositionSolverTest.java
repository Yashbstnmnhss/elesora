package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class CompositionSolverTest {
    private static ElementTable table() {
        return ElementTableGenerator.generate(424242L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    @Test
    void everyFamilyGetsAComposition() {
        ElementTable table = table();
        for (String family : List.of("elesora:planks_family", "elesora:wool_family",
                "minecraft:stone", "minecraft:diamond", "elesora:something_new")) {
            Optional<List<ElementCount>> composition = CompositionSolver.solve(table, family);
            assertTrue(composition.isPresent(), "no composition for " + family);
            assertTrue(CompoundGenerator.validComposition(table, composition.get()),
                    "composition must be valence-feasible: " + family);
        }
    }

    @Test
    void assignmentIsDeterministic() {
        ElementTable table = table();
        List<ElementCount> first = CompositionSolver.solve(table, "elesora:planks_family").orElseThrow();
        List<ElementCount> second = CompositionSolver.solve(table, "elesora:planks_family").orElseThrow();
        assertEquals(first, second, "same family must always map to the same composition");
    }

    @Test
    void differentTargetsDifferWhileSameTargetsAgree() {
        ElementTable table = table();
        List<ElementCount> cold = CompositionSolver.solve(table, "probe",
                Map.of("reactivity", 0.5, "cohesion", 1.0)).orElseThrow();
        List<ElementCount> hot = CompositionSolver.solve(table, "probe",
                Map.of("reactivity", 9.0, "cohesion", 8.0)).orElseThrow();
        List<ElementCount> same = CompositionSolver.solve(table, "probe",
                Map.of("reactivity", 9.0, "cohesion", 8.0)).orElseThrow();
        assertEquals(hot, same, "same targets must give the same composition");
        assertNotEquals(cold, hot, "different targets must not collapse to one composition");
    }

    @Test
    void massFollowsFromComposition() {
        ElementTable table = table();
        List<ElementCount> composition = CompositionSolver.solve(table, "elesora:planks_family").orElseThrow();
        double mass = CompositionSolver.mass(table, composition);
        assertTrue(mass > 0.0, "standard mass must be positive");
        String formula = CompositionSolver.formula(table, composition);
        assertNotNull(formula);
        assertTrue(formula.length() >= 1);
    }

    @Test
    void profilesSteerComposition() {
        ElementTable table = table();
        List<ElementCount> hot = CompositionSolver.solve(table, "profile_hot", Map.of("reactivity", 9.5))
                .orElseThrow();
        List<ElementCount> cold = CompositionSolver.solve(table, "profile_cold", Map.of("reactivity", 0.5))
                .orElseThrow();
        double hotValue = CompositionSolver.mean(table, hot, "reactivity");
        double coldValue = CompositionSolver.mean(table, cold, "reactivity");
        assertTrue(hotValue > coldValue,
                "profile constraint must steer selection: hot=" + hotValue + " cold=" + coldValue);
    }

    @Test
    void profiledCompositionsStayFeasible() {
        ElementTable table = table();
        List<ElementCount> composition = CompositionSolver.solve(table, "profile_feasible",
                Map.of("cohesion", 9.0, "affinity", 1.0)).orElseThrow();
        assertTrue(CompoundGenerator.validComposition(table, composition));
    }

    @Test
    void nullTableIsHandled() {
        assertTrue(CompositionSolver.solve(null, "x").isEmpty());
    }
}
