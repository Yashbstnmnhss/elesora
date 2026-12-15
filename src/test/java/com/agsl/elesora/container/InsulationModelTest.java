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
    void volumeDerivedAreaConductanceAndBiotGuard() {
        assertEquals(6.0, InsulationModel.surfaceArea(1.0), 1.0e-9);
        assertEquals(6.0 * Math.pow(0.125, 2.0 / 3.0), InsulationModel.surfaceArea(0.125), 1.0e-9);
        assertEquals(12.0, InsulationModel.conductance(2.0, 6.0), 1.0e-9);
        double length = InsulationModel.characteristicLength(1.0, 6.0);
        assertEquals(1.0 / 6.0, length, 1.0e-9);
        double bi = InsulationModel.biotNumber(12.0, length, 2.0);
        assertEquals(1.0, bi, 1.0e-9);
        assertTrue(InsulationModel.lumpedValid(bi, 0.1) == false);
        assertTrue(InsulationModel.lumpedValid(
                InsulationModel.biotNumber(1.0, length, 2.0), 0.1));
        assertEquals(Double.POSITIVE_INFINITY,
                InsulationModel.biotNumber(1.0, length, 0.0));
    }

    @Test
    void wallExchangeConservesEnergy() {
        ThermoSystem system = new ThermoSystem(Boundary.SEALED, 400.0, 1.0, 8);
        system.setWallState(5.0, 300.0);
        double heat = system.exchangeWithWall(10.0, 1.0);
        assertEquals(5500.0 / 15.0, system.temperature(), 1.0e-9);
        assertEquals(5500.0 / 15.0, system.wallTemperature(), 1.0e-9);
        assertEquals(10.0 * 400.0 + 5.0 * 300.0,
                10.0 * system.temperature() + 5.0 * system.wallTemperature(), 1.0e-9);
        assertTrue(heat < 0.0);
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
