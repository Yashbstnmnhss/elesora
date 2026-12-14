package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class GasFieldTest {
    @Test
    void gasSpreadsToNeighborNodes() {
        GasGrid grid = new GasGrid();
        grid.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        for (int tick = 0; tick < 30; tick++) {
            grid.tick(300.0, (GasGrid.Collider) null);
        }
        assertTrue(grid.sampleAmount(2.5, 0.5, 0.5, 1.2) > 0.01,
                "gas diffuses into neighboring nodes");
        assertTrue(grid.size() > 1, "grid grows as gas spreads");
    }

    @Test
    void lightGasMovesUpwardAndHeavyGasDownward() {
        GasGrid light = new GasGrid();
        light.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0x00FF00, 0.1);
        GasGrid heavy = new GasGrid();
        heavy.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0x0000FF, 0.9);
        for (int tick = 0; tick < 40; tick++) {
            light.tick(300.0, (GasGrid.Collider) null);
            heavy.tick(300.0, (GasGrid.Collider) null);
        }
        double lightAbove = light.sampleAmount(0.5, 2.5, 0.5, 1.5);
        double lightBelow = light.sampleAmount(0.5, -1.5, 0.5, 1.5);
        double heavyAbove = heavy.sampleAmount(0.5, 2.5, 0.5, 1.5);
        double heavyBelow = heavy.sampleAmount(0.5, -1.5, 0.5, 1.5);
        assertTrue(lightAbove > lightBelow, "light gas rises: " + lightAbove + " > " + lightBelow);
        assertTrue(heavyBelow > heavyAbove, "heavy gas sinks: " + heavyBelow + " > " + heavyAbove);
    }

    @Test
    void collisionKeepsGasInside() {
        GasGrid grid = new GasGrid();
        grid.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        GasGrid.Collider walls = (x, y, z) -> y >= 1;
        for (int tick = 0; tick < 40; tick++) {
            grid.tick(300.0, walls);
        }
        assertTrue(grid.sampleAmount(0.5, 2.5, 0.5, 0.6) < 0.05,
                "gas does not cross a blocking boundary");
    }

    @Test
    void zeroConductanceBlocksSpread() {
        GasGrid grid = new GasGrid();
        grid.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        GasGrid.Conductance sealed = (fromX, fromY, fromZ, toX, toY, toZ) -> 0.0;
        for (int tick = 0; tick < 20; tick++) {
            grid.tick(300.0, sealed);
        }
        assertEquals(1, grid.size(), "no neighbour nodes are created without conductance");
        assertTrue(grid.sampleAmount(0.5, 0.5, 0.5, 1.0) > 0.0, "mass stays in the cell");
    }

    @Test
    void partialConductanceSpreadsSlower() {
        GasGrid open = new GasGrid();
        GasGrid half = new GasGrid();
        open.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        half.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        GasGrid.Conductance openGate = (fromX, fromY, fromZ, toX, toY, toZ) -> 1.0;
        GasGrid.Conductance halfGate = (fromX, fromY, fromZ, toX, toY, toZ) -> 0.5;
        for (int tick = 0; tick < 20; tick++) {
            open.tick(300.0, openGate);
            half.tick(300.0, halfGate);
        }
        assertTrue(open.size() > half.size(),
                "higher conductance spreads into more nodes: " + open.size() + " vs " + half.size());
    }

    @Test
    void mixedColorsBlend() {
        GasGrid grid = new GasGrid();
        grid.inject(0.5, 0.5, 0.5, 1.0, 300.0, 0xFF0000, 0.5);
        grid.inject(0.5, 0.5, 0.5, 1.0, 300.0, 0x0000FF, 0.5);
        int color = grid.nodes().getFirst().color();
        assertTrue(((color >> 16) & 0xFF) > 40, "red survives mixing: " + Integer.toHexString(color));
        assertTrue((color & 0xFF) > 40, "blue survives mixing: " + Integer.toHexString(color));
    }

    @Test
    void ventRemovesMass() {
        GasGrid grid = new GasGrid();
        grid.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        GasGrid.Body body = grid.bodies().getFirst();
        double before = body.amount();
        grid.ventBody(body, 0.25);
        double after = grid.nodes().stream().mapToDouble(GasGrid.Node::amount).sum();
        assertTrue(after < before, "venting removes gas: " + before + " -> " + after);
    }
}
