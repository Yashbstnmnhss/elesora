package com.agsl.elesora.container;

import com.agsl.elesora.binding.PorosityRules;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InsulationModelTest {
    @Test
    void denseSolidKeepsItsConductivity() {
        assertEquals(2.0, InsulationModel.porosityConductivity(2.0, 0.0), 0.0001);
    }

    @Test
    void porosityDropsConductivity() {
        double dense = InsulationModel.porosityConductivity(2.0, 0.1);
        double porous = InsulationModel.porosityConductivity(2.0, 0.8);
        assertTrue(porous < dense, "more pores must insulate better: " + dense + " vs " + porous);
        assertTrue(porous < 0.25, "highly porous material must approach gas conductivity: " + porous);
    }

    @Test
    void sameMassDifferentStructureDiffers() {
        double packedIce = InsulationModel.porosityConductivity(2.2, 0.05);
        double snow = InsulationModel.porosityConductivity(2.2, 0.85);
        assertTrue(snow < packedIce, "same substance, different structure must differ");
    }

    @Test
    void porosityIsClamped() {
        assertEquals(2.0, InsulationModel.porosityConductivity(2.0, -1.0), 0.0001);
        double saturated = InsulationModel.porosityConductivity(2.0, 2.0);
        assertTrue(saturated < 0.05);
    }

    @Test
    void conductivityCoefficientsComeFromPorosityRules() {
        PorosityRules original = PorosityRules.Holder.get();
        try {
            PorosityRules.Holder.set(
                    new PorosityRules(Map.of(), 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.25, 2.0));
            assertEquals(0.25, InsulationModel.porosityConductivity(0.0, 1.0), 0.0001);
            assertEquals(2.0 * 0.0625 + 0.25 * 0.75,
                    InsulationModel.porosityConductivity(2.0, 0.75), 0.0001);
        } finally {
            PorosityRules.Holder.set(original);
        }
    }
}
