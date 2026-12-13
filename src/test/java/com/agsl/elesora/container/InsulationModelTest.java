package com.agsl.elesora.container;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InsulationModelTest {
    @Test
    void denseSolidKeepsItsConductivity() {
        assertEquals(2.0, InsulationModel.effectiveConductivity(2.0, 0.0), 0.0001);
    }

    @Test
    void porosityDropsConductivity() {
        double dense = InsulationModel.effectiveConductivity(2.0, 0.1);
        double porous = InsulationModel.effectiveConductivity(2.0, 0.8);
        assertTrue(porous < dense, "more pores must insulate better: " + dense + " vs " + porous);
        assertTrue(porous < 0.25, "highly porous material must approach gas conductivity: " + porous);
    }

    @Test
    void sameMassDifferentStructureDiffers() {
        double packedIce = InsulationModel.effectiveConductivity(2.2, 0.05);
        double snow = InsulationModel.effectiveConductivity(2.2, 0.85);
        assertTrue(snow < packedIce, "same substance, different structure must differ");
    }

    @Test
    void porosityIsClamped() {
        assertEquals(2.0, InsulationModel.effectiveConductivity(2.0, -1.0), 0.0001);
        double saturated = InsulationModel.effectiveConductivity(2.0, 2.0);
        assertTrue(saturated < 0.05);
    }
}
