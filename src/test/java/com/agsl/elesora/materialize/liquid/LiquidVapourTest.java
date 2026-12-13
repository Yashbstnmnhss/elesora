package com.agsl.elesora.materialize.liquid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidVapourTest {
    private static com.agsl.elesora.substance.compound.Compound compound() {
        com.agsl.elesora.substance.element.ElementTable table =
                new com.agsl.elesora.substance.element.ElementTable(1234L,
                        java.util.List.of(new com.agsl.elesora.substance.element.Element(0, 1, 1,
                                "A", "a", 2, 5, 5.0, 4, 40.0, java.util.List.of(), false)));
        return com.agsl.elesora.substance.compound.CompoundGenerator.create(table,
                java.util.List.of(new com.agsl.elesora.substance.compound.ElementCount(0, 2)));
    }

    @Test
    void saturationPressureIsPositiveAndFinite() {
        double cold = LiquidVapour.saturationPressure(compound(), 50.0);
        double warm = LiquidVapour.saturationPressure(compound(), 500.0);
        assertTrue(cold > 0.0 && Double.isFinite(cold));
        assertTrue(warm > 0.0 && Double.isFinite(warm));
    }

    @Test
    void condensationNeedsSupersaturation() {
        assertEquals(0.0, LiquidVapour.condensationMoles(0.5, 1.0, 2.0), 1.0e-9);
        assertEquals(0.0, LiquidVapour.condensationMoles(1.0, 1.0, 2.0), 1.0e-9);
        assertEquals(1.0, LiquidVapour.condensationMoles(1.5, 1.0, 2.0), 1.0e-9);
        assertEquals(4.0, LiquidVapour.condensationMoles(10.0, 1.0, 2.0), 1.0e-9);
    }

    @Test
    void zeroSaturationAbsorbsNothing() {
        assertEquals(0.0, LiquidVapour.condensationMoles(5.0, 0.0, 2.0), 1.0e-9);
    }
}
