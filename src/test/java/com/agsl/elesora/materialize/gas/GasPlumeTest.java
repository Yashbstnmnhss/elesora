package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behaviour of a cloud in an open system: it must widen sideways, get thinner over time and
 * eventually dissipate below a critical concentration. These are the properties that were
 * missing when gas froze into a static vertical column.
 */
@ExtendWith(ThermoRulesExtension.class)
class GasPlumeTest {
    private static final int RED = 0xFF0000;
    private static final double VENT_RATE = 0.006;

    private static GasGrid openCloud() {
        GasGrid grid = new GasGrid();
        grid.setBudget(4096);
        grid.setDiffusion(0.05);
        grid.setBuoyancy(0.35);
        grid.setAtmosphereDensity(0.5);
        for (int i = 0; i < 20; i++) {
            grid.inject(0.5 + (i % 2) * 0.6, 0.0, 0.5 + (i % 3) * 0.4, 0.8, 300.0, RED, 0.2);
        }
        return grid;
    }

    private static void step(GasGrid grid, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            grid.tick(300.0, (GasGrid.Conductance) null);
            List<GasGrid.Body> bodies = grid.bodies();
            for (GasGrid.Body body : bodies) {
                grid.ventBoundary(body, VENT_RATE, null);
            }
        }
    }

    private static double total(GasGrid grid) {
        double total = 0.0;
        for (GasGrid.Node node : grid.nodes()) {
            total += node.amount();
        }
        return total;
    }

    private static double extent(GasGrid grid, int axis) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        double fallback = 0.0;
        for (GasGrid.Node node : grid.nodes()) {
            int value = axis == 0 ? node.x() : axis == 1 ? node.y() : node.z();
            min = Math.min(min, value);
            max = Math.max(max, value + 1.0);
            fallback = 1.0;
        }
        return min == Double.MAX_VALUE ? fallback : max - min;
    }

    @Test
    void openCloudWidensSidewaysInsteadOfStackingUp() {
        GasGrid grid = openCloud();
        step(grid, 120);
        double widthX = extent(grid, 0);
        double widthZ = extent(grid, 2);
        double height = extent(grid, 1);
        assertTrue(widthX >= 5.0, "cloud spreads on X: " + widthX);
        assertTrue(widthZ >= 5.0, "cloud spreads on Z: " + widthZ);
        assertTrue(height <= 1.8 * Math.max(widthX, widthZ),
                "cloud is not a vertical column: height=" + height + " widthX=" + widthX
                        + " widthZ=" + widthZ);
    }

    @Test
    void openCloudGetsThinnerAndThenDissipates() {
        GasGrid grid = openCloud();
        double start = total(grid);
        step(grid, 100);
        double thinned = total(grid);
        assertTrue(thinned < start * 0.9, "cloud loses mass while mixing with air: "
                + start + " -> " + thinned);
        step(grid, 500);
        assertTrue(total(grid) < thinned * 0.5,
                "cloud keeps thinning: " + thinned + " -> " + total(grid));
        step(grid, 1200);
        assertEquals(0, grid.size(), "cloud dissipates completely below the critical amount");
    }

    @Test
    void concentratedCellsSurviveLongerThanThinOnes() {
        GasGrid grid = openCloud();
        step(grid, 40);
        double peak = 0.0;
        for (GasGrid.Node node : grid.nodes()) {
            peak = Math.max(peak, node.amount());
        }
        assertTrue(peak > 0.05, "the cloud still has a dense core: " + peak);
    }

    @Test
    void entrainmentWidensThePlume() {
        GasGrid calm = openCloud();
        calm.setEntrainment(0.0);
        GasGrid swirling = openCloud();
        swirling.setEntrainment(2.5);
        for (int tick = 0; tick < 80; tick++) {
            calm.tick(300.0, (GasGrid.Conductance) null);
            swirling.tick(300.0, (GasGrid.Conductance) null);
        }
        double calmWidth = Math.max(extent(calm, 0), extent(calm, 2));
        double swirlingWidth = Math.max(extent(swirling, 0), extent(swirling, 2));
        assertTrue(swirlingWidth > calmWidth + 1.0,
                "entrainment spreads the plume: calm=" + calmWidth + " swirling=" + swirlingWidth);
    }

    @Test
    void traceCellIsRemovedBelowCriticalConcentration() {
        GasGrid grid = new GasGrid();
        grid.inject(0.5, 0.5, 0.5, 0.002, 300.0, RED, 0.2);
        for (int tick = 0; tick < 120; tick++) {
            grid.tick(300.0, (GasGrid.Conductance) null);
            for (GasGrid.Body body : grid.bodies()) {
                grid.ventBoundary(body, VENT_RATE, null);
            }
        }
        assertEquals(0, grid.size(), "trace gas disappears in open air");
    }
}
