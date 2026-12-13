package com.agsl.elesora.materialize.liquid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LiquidVolumeTest {
    @Test
    void sourceIsFullAndFlowingScalesDown() {
        assertEquals(1.0, LiquidVolume.ofLevel(0), 1.0e-9);
        assertEquals(0.875, LiquidVolume.ofLevel(1), 1.0e-9);
        assertEquals(0.5, LiquidVolume.ofLevel(4), 1.0e-9);
        assertEquals(0.125, LiquidVolume.ofLevel(7), 1.0e-9);
        assertEquals(1.0, LiquidVolume.ofLevel(8), 1.0e-9);
    }

    @Test
    void levelRoundTrip() {
        for (int level = 0; level <= 7; level++) {
            double volume = LiquidVolume.ofLevel(level);
            assertEquals(level == 0 ? 0 : level, LiquidVolume.toLevel(volume));
        }
    }

    @Test
    void clampsToCellCapacity() {
        assertEquals(1.0, LiquidVolume.clamp(3.0), 1.0e-9);
        assertEquals(0.0, LiquidVolume.clamp(-1.0), 1.0e-9);
    }
}
