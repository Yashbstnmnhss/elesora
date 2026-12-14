package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasRules;
import com.agsl.elesora.thermo.ThermoHolder;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(ThermoRulesExtension.class)
class GasRulesTest {
    @Test
    void codecReadsDatapackOverrides() {
        GasRules rules = GasRules.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {
                  "diffusion": 0.09,
                  "turbulence": 0.002,
                  "boundary_vent": false
                }
                """)).getOrThrow();
        assertEquals(0.09, rules.diffusion(), 1.0e-9);
        assertEquals(0.002, rules.turbulence(), 1.0e-9);
        assertFalse(rules.boundaryVent());
        assertEquals(GasRules.DEFAULT.ambientPressure(), rules.ambientPressure(), 1.0e-9);
    }

    @Test
    void pressureComesFromTheThermodynamicGasConstant() {
        GasGrid grid = new GasGrid();
        grid.configure(new GasRules(1.0, 0.05, 0.004, 0.8, 0.6, 0.5, 0.006, 0.003, 0.5,
                0.02, true));
        grid.inject(0.5, 0.5, 0.5, 2.0, 300.0, 0xFF0000, 0.5);
        double expected = 2.0 * 300.0 * ThermoHolder.get().gasConstant();
        assertEquals(expected, grid.pressureAt(0, 0, 0), 1.0e-9);
    }

    @Test
    void configuredDiffusionChangesSpread() {
        GasGrid fast = new GasGrid();
        fast.configure(new GasRules(1.0, 0.2, 0.004, 0.8, 0.6, 0.5, 0.006,
                0.003, 0.5, 0.02, true));
        GasGrid slow = new GasGrid();
        slow.configure(new GasRules(1.0, 0.01, 0.004, 0.8, 0.6, 0.5, 0.006,
                0.003, 0.5, 0.02, true));
        fast.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        slow.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        for (int tick = 0; tick < 20; tick++) {
            fast.tick(300.0, (GasGrid.Conductance) null);
            slow.tick(300.0, (GasGrid.Conductance) null);
        }
        assertTrue(fast.size() > slow.size(), "faster diffusion spreads wider: "
                + fast.size() + " vs " + slow.size());
    }
}
