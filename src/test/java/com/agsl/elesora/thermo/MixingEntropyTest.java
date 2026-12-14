package com.agsl.elesora.thermo;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MixingEntropyTest {
    private static final double GAS_CONSTANT = 0.012;
    private static final ThermoRules RULES = new ThermoRules(293.0, 1.0, GAS_CONSTANT, 1000.0,
            List.of(), List.of(new EnergyTerm("mix", 1.0)), Map.of(), Map.of());
    private static final ThermoRules NO_MIX = new ThermoRules(293.0, 1.0, GAS_CONSTANT, 1000.0,
            List.of(), List.of(), Map.of(), Map.of());

    @Test
    void equimolarBinaryFollowsTheIdealFormula() {
        double expected = GAS_CONSTANT * Math.log(2.0);
        double entropy = FreeEnergy.mixingEntropy(Map.of("a", 0.5, "b", 0.5), RULES);
        assertEquals(Math.round(expected * 100.0) / 100.0, entropy, 1.0e-9);
    }

    @Test
    void singleComponentHasNoMixingEntropy() {
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of("a", 1.0), RULES), 1.0e-12);
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of(), RULES), 1.0e-12);
    }

    @Test
    void fractionsAreNormalizedBeforeTheLogarithm() {
        double normalized = FreeEnergy.mixingEntropy(Map.of("a", 0.25, "b", 0.25), RULES);
        double equimolar = FreeEnergy.mixingEntropy(Map.of("a", 0.5, "b", 0.5), RULES);
        assertEquals(equimolar, normalized, 1.0e-9);
    }

    @Test
    void missingDatapackTermDisablesMixingEntropy() {
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of("a", 0.5, "b", 0.5), NO_MIX), 1.0e-12);
    }

    @Test
    void mixingGibbsIsNegativeAndScalesWithTemperature() {
        double cold = FreeEnergy.mixingGibbs(Map.of("a", 0.5, "b", 0.5), 200.0, RULES);
        double hot = FreeEnergy.mixingGibbs(Map.of("a", 0.5, "b", 0.5), 400.0, RULES);
        assertTrue(cold < 0.0, "ideal mixing must lower free energy: " + cold);
        assertTrue(hot < cold, "higher temperature favours mixing: " + cold + " vs " + hot);
    }
}
