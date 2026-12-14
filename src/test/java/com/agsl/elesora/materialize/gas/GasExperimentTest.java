package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class GasExperimentTest {
    private static final int RED = 0xFF0000;
    private static final int BLUE = 0x0000FF;

    private static GasGrid.Conductance partition(boolean open) {
        return (fromX, fromY, fromZ, toX, toY, toZ) -> {
            int low = Math.min(fromX, toX);
            int high = Math.max(fromX, toX);
            if (low == 3 && high == 4) {
                return open ? 1.0 : 0.0;
            }
            return 1.0;
        };
    }

    private static GasGrid.Conductance orifice() {
        return (fromX, fromY, fromZ, toX, toY, toZ) -> {
            int low = Math.min(fromX, toX);
            int high = Math.max(fromX, toX);
            if (low == 3 && high == 4) {
                return fromY == 0 && fromZ == 0 ? 1.0 : 0.0;
            }
            return 1.0;
        };
    }

    @Test
    void secondCloudDoesNotStealTheFirst() {
        GasGrid grid = new GasGrid();
        grid.setBudget(4096);
        grid.inject(1.5, 0.5, 0.5, 8.0, 300.0, RED, 0.5);
        for (int tick = 0; tick < 80; tick++) {
            grid.tick(300.0, (GasGrid.Collider) null);
        }
        double redBefore = grid.samplePart(RED, 1.5, 0.5, 0.5, 2.0);
        grid.inject(20.5, 0.5, 0.5, 8.0, 300.0, BLUE, 0.5);
        for (int tick = 0; tick < 80; tick++) {
            grid.tick(300.0, (GasGrid.Collider) null);
        }
        double redAfter = grid.samplePart(RED, 1.5, 0.5, 0.5, 2.0);
        assertTrue(redAfter > redBefore * 0.7,
                "old cloud is not teleported/absorbed: " + redBefore + " -> " + redAfter);
        assertTrue(grid.samplePart(BLUE, 20.5, 0.5, 0.5, 2.0) > 0.2,
                "new cloud exists at its own position");
        assertEquals(8.0, grid.totalPart(RED), 0.3, "old cloud mass is conserved");
    }

    @Test
    void freeExpansionIntoVacuumKeepsMassAndTemperature() {
        GasGrid grid = new GasGrid();
        grid.setBudget(65536);
        grid.inject(2.5, 0.5, 0.5, 32.0, 300.0, RED, 0.5);
        for (int tick = 0; tick < 120; tick++) {
            grid.tick(300.0, partition(false));
        }
        assertTrue(grid.sampleAmount(5.5, 0.5, 0.5, 1.5) < 0.05,
                "gas stays on the high-pressure side while the partition is closed");
        for (int tick = 0; tick < 300; tick++) {
            grid.tick(300.0, partition(true));
        }
        double right = grid.sampleAmount(5.5, 0.5, 0.5, 1.5);
        assertTrue(right > 0.10, "gas expands freely into vacuum: right=" + right);
        assertEquals(32.0, grid.totalPart(RED), 0.6, "free expansion conserves mass");
        assertEquals(300.0, grid.sampleTemperature(3.5, 0.5, 0.5, 6.0), 1.0,
                "free expansion keeps temperature");
    }

    @Test
    void throttlingThroughOrificeFlowsAndCools() {
        GasGrid ideal = new GasGrid();
        GasGrid cooled = new GasGrid();
        ideal.setBudget(65536);
        cooled.setBudget(65536);
        cooled.setThrottleCooling(2.0);
        ideal.inject(2.5, 0.5, 0.5, 32.0, 300.0, RED, 0.5);
        cooled.inject(2.5, 0.5, 0.5, 32.0, 300.0, RED, 0.5);
        double idealMin = 300.0;
        double cooledMin = 300.0;
        for (int tick = 0; tick < 300; tick++) {
            ideal.tick(300.0, orifice());
            cooled.tick(300.0, orifice());
            if (ideal.sampleAmount(5.5, 0.5, 0.5, 1.5) > 0.02) {
                idealMin = Math.min(idealMin, ideal.sampleTemperature(5.5, 0.5, 0.5, 1.5));
            }
            if (cooled.sampleAmount(5.5, 0.5, 0.5, 1.5) > 0.02) {
                cooledMin = Math.min(cooledMin, cooled.sampleTemperature(5.5, 0.5, 0.5, 1.5));
            }
        }
        double idealRight = ideal.sampleAmount(5.5, 0.5, 0.5, 1.5);
        double cooledRight = cooled.sampleAmount(5.5, 0.5, 0.5, 1.5);
        assertTrue(idealRight > 0.1, "gas passes through the orifice: " + idealRight);
        assertTrue(cooledRight > 0.1, "cooled gas also passes: " + cooledRight);
        assertEquals(32.0, ideal.totalPart(RED), 0.6, "throttling conserves mass");
        assertTrue(cooledMin < idealMin - 0.05,
                "throttling cooling lowers downstream temperature: "
                        + cooledMin + " vs " + idealMin);
    }

    @Test
    void separatedGasesMixToEquilibriumWhenPartitionRemoved() {
        GasGrid grid = new GasGrid();
        grid.setBudget(65536);
        grid.inject(1.5, 0.5, 0.5, 8.0, 300.0, RED, 0.5);
        grid.inject(6.5, 0.5, 0.5, 8.0, 300.0, BLUE, 0.5);
        for (int tick = 0; tick < 80; tick++) {
            grid.tick(300.0, partition(false));
        }
        assertTrue(grid.samplePart(BLUE, 0.5, 0.5, 0.5, 2.0) < 0.05,
                "blue stays on its side while the partition is closed");
        assertTrue(grid.samplePart(RED, 6.5, 0.5, 0.5, 2.0) < 0.05,
                "red stays on its side while the partition is closed");
        for (int tick = 0; tick < 800; tick++) {
            grid.tick(300.0, partition(true));
        }
        assertEquals(8.0, grid.totalPart(RED), 0.3, "red mass is conserved");
        assertEquals(8.0, grid.totalPart(BLUE), 0.3, "blue mass is conserved");
        double redRight = grid.nodes().stream().filter(node -> node.x() >= 4)
                .mapToDouble(node -> GasGrid.partMoles(node, RED)).sum();
        double blueLeft = grid.nodes().stream().filter(node -> node.x() <= 3)
                .mapToDouble(node -> GasGrid.partMoles(node, BLUE)).sum();
        assertTrue(redRight > 0.5, "red reaches the far side after the partition opens: " + redRight);
        assertTrue(blueLeft > 0.5, "blue reaches the far side after the partition opens: " + blueLeft);
    }
}
