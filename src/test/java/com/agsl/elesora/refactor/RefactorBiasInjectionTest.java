package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.substance.element.WorldTableFactory;
import com.agsl.elesora.thermo.ThermoRulesFixture;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorBiasInjectionTest {
    private static final long SEED = 4242L;
    private static final Map<String, Double> DEFAULT_BIAS = Map.of();
    private static final Map<String, Double> EXPLICIT_BIAS = Map.copyOf(Map.of(
            "energy", 0.2, "reactivity", 0.15));
    private static final List<String> FAMILIES = List.of(
            "elesora:planks_family", "minecraft:stone", "minecraft:diamond",
            "elesora:something_new");

    private static ElementTable table(Map<String, Double> bias) {
        return WorldTableFactory.generateHealthy(SEED, bias,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRulesFixture.RULES);
    }

    private static double meanEnergy(ElementTable table) {
        double total = 0.0;
        for (Element element : table.elements()) {
            total += element.energy();
        }
        return total / table.elements().size();
    }

    private static void assertSameElements(ElementTable left, ElementTable right) {
        assertEquals(left.seed(), right.seed(), "table seed must match");
        assertEquals(left.elements().size(), right.elements().size(), "element count must match");
        for (int i = 0; i < left.elements().size(); i++) {
            Element a = left.elements().get(i);
            Element b = right.elements().get(i);
            String at = " at index " + i;
            assertEquals(a.index(), b.index(), "index" + at);
            assertEquals(a.period(), b.period(), "period" + at);
            assertEquals(a.group(), b.group(), "group" + at);
            assertEquals(a.symbol(), b.symbol(), "symbol" + at);
            assertEquals(a.key(), b.key(), "key" + at);
            assertEquals(a.valence(), b.valence(), "valence" + at);
            assertEquals(a.affinity(), b.affinity(), "affinity" + at);
            assertEquals(a.cohesion(), b.cohesion(), "cohesion" + at);
            assertEquals(a.reactivity(), b.reactivity(), "reactivity" + at);
            assertEquals(a.energy(), b.energy(), "energy" + at);
            assertEquals(a.tags(), b.tags(), "tags" + at);
            assertEquals(a.anomalous(), b.anomalous(), "anomalous" + at);
            assertEquals(a.coreCount(), b.coreCount(), "coreCount" + at);
            assertEquals(a.abundance(), b.abundance(), "abundance" + at);
            assertEquals(a.stable(), b.stable(), "stable" + at);
        }
        assertEquals(left, right, "element table must match item by item");
    }

    private static List<List<ElementCount>> compositions(ElementTable table) {
        CompositionSolver.clear();
        List<List<ElementCount>> solved = new ArrayList<>();
        for (String family : FAMILIES) {
            Optional<List<ElementCount>> composition = CompositionSolver.solve(table, family);
            assertTrue(composition.isPresent(), "no composition for " + family);
            solved.add(composition.orElseThrow());
        }
        return solved;
    }

    @Test
    void defaultBiasTwiceMatchesGeneratorAndCompositions() {
        ElementTable first = table(DEFAULT_BIAS);
        ElementTable second = table(DEFAULT_BIAS);
        assertSameElements(first, second);
        assertSameElements(first, WorldTableFactory.generateHealthy(SEED,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRulesFixture.RULES));
        assertSameElements(first, ElementTableGenerator.generate(first.seed(),
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT));
        assertEquals(compositions(first), compositions(second),
                "default bias compositions must match family by family");
    }

    @Test
    void explicitBiasTwiceMatchesAndStillAppliesBias() {
        ElementTable first = table(EXPLICIT_BIAS);
        ElementTable second = table(EXPLICIT_BIAS);
        assertSameElements(first, second);
        assertEquals(compositions(first), compositions(second),
                "explicit bias compositions must match family by family");
        assertTrue(meanEnergy(first) > meanEnergy(table(DEFAULT_BIAS)),
                "explicit energy bias must raise the mean energy");
    }
}
