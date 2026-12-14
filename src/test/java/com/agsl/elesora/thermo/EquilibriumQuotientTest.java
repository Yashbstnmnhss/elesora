package com.agsl.elesora.thermo;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EquilibriumQuotientTest {
    private static final ThermoRules RULES = new ThermoRules(293.0, 1.0, 0.012, 1000.0,
            List.of(), List.of(), Map.of(), Map.of());

    @Test
    void unitQuotientRecoversTheStandardConstant() {
        double standard = FreeEnergy.equilibriumConstant(-100.0, 300.0, RULES);
        assertEquals(standard, FreeEnergy.equilibriumConstant(-100.0, 300.0, RULES, 1.0), 1.0e-12);
        assertEquals(standard, FreeEnergy.equilibriumConstant(-100.0, 300.0, RULES, 0.0), 1.0e-12);
    }

    @Test
    void quotientScalesTheConstantInversely() {
        double base = FreeEnergy.equilibriumConstant(-100.0, 300.0, RULES, 1.0);
        double shifted = FreeEnergy.equilibriumConstant(-100.0, 300.0, RULES, 4.0);
        assertEquals(base / 4.0, shifted, 1.0e-12);
    }

    @Test
    void reactionGibbsAddsTheLogarithmicTerm() {
        double delta = FreeEnergy.reactionGibbs(-100.0, 300.0, RULES, Math.E);
        assertEquals(-100.0 + 0.012 * 300.0, delta, 1.0e-9);
        assertEquals(-100.0, FreeEnergy.reactionGibbs(-100.0, 300.0, RULES, 1.0), 1.0e-9);
    }

    @Test
    void quotientFollowsSpeciesDeltaAndPressure() {
        assertEquals(1.0, FreeEnergy.reactionQuotient(2, 2, 5.0, 1.0), 1.0e-12);
        assertEquals(4.0, FreeEnergy.reactionQuotient(1, 3, 2.0, 1.0), 1.0e-12);
        assertEquals(0.25, FreeEnergy.reactionQuotient(3, 1, 2.0, 1.0), 1.0e-12);
        assertTrue(FreeEnergy.reactionQuotient(0, 2, 4.0, 1.0)
                > FreeEnergy.reactionQuotient(0, 2, 1.0, 1.0));
    }

    @Test
    void pressureDisfavoursReactionsThatIncreaseSpeciesCount() {
        double low = FreeEnergy.reactionGibbs(-100.0, 300.0, RULES,
                FreeEnergy.reactionQuotient(1, 3, 1.0, 1.0));
        double high = FreeEnergy.reactionGibbs(-100.0, 300.0, RULES,
                FreeEnergy.reactionQuotient(1, 3, 9.0, 1.0));
        assertTrue(high > low, "more products than reactants must cost free energy at high pressure");
    }
}
