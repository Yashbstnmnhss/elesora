package com.agsl.elesora.materialize.liquid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LatentHeatTest {
    @Test
    void latentEnergyScalesWithAtoms() {
        assertTrue(LatentHeat.energy(4) > LatentHeat.energy(2));
        assertTrue(LatentHeat.energy(2) > 0.0);
    }

    @Test
    void fractionalMolesAndZeroCapacity() {
        assertEquals(LatentHeat.energy(1) / 8, LatentHeat.delta(0.25, 2), 1.0e-12);
        assertEquals(0, LatentHeat.delta(1, 0));
        assertEquals(0, LatentHeat.delta(-1, 2));
    }
}
