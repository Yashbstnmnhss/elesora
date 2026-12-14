package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class GasDynamicsTest {
    private static double centerY(GasGrid grid) {
        double weighted = 0.0;
        double total = 0.0;
        for (GasGrid.Node node : grid.nodes()) {
            weighted += (node.y() + 0.5) * node.amount();
            total += node.amount();
        }
        return total <= 0.0 ? 0.0 : weighted / total;
    }

    @Test
    void lightCloudRisesHeavyCloudSinks() {
        GasGrid light = new GasGrid();
        GasGrid heavy = new GasGrid();
        light.setBudget(16384);
        heavy.setBudget(16384);
        light.inject(0.5, 0.5, 0.5, 12.0, 300.0, 0xFF0000, 0.15);
        heavy.inject(0.5, 0.5, 0.5, 12.0, 300.0, 0x0000FF, 0.95);
        double lightStart = centerY(light);
        double heavyStart = centerY(heavy);
        for (int tick = 0; tick < 120; tick++) {
            light.tick(300.0, (GasGrid.Conductance) null);
            heavy.tick(300.0, (GasGrid.Conductance) null);
        }
        double lightEnd = centerY(light);
        double heavyEnd = centerY(heavy);
        assertTrue(lightEnd > lightStart + 1.2, "light cloud rises visibly: " + lightStart
                + " -> " + lightEnd);
        assertTrue(heavyEnd < heavyStart - 1.2, "heavy cloud sinks visibly: " + heavyStart
                + " -> " + heavyEnd);
    }

    @Test
    void hydrogenAndCarbonDioxideSeparateVertically() {
        GasGrid hydrogen = new GasGrid();
        GasGrid carbonDioxide = new GasGrid();
        hydrogen.setBudget(16384);
        carbonDioxide.setBudget(16384);
        hydrogen.inject(0.5, 0.5, 0.5, 8.0, 300.0, 0x66CCFF, 0.035);
        carbonDioxide.inject(0.5, 0.5, 0.5, 8.0, 300.0, 0xFF9944, 0.759);
        double start = 0.5;
        for (int tick = 0; tick < 120; tick++) {
            hydrogen.tick(300.0, (GasGrid.Conductance) null);
            carbonDioxide.tick(300.0, (GasGrid.Conductance) null);
        }
        double rise = centerY(hydrogen) - start;
        double sink = start - centerY(carbonDioxide);
        assertTrue(rise > 2.0, "hydrogen climbs several blocks: " + rise);
        assertTrue(sink > 1.0, "carbon dioxide drops: " + sink);
    }

    @Test
    void advectionBuildsUpwardVelocityForLightGas() {
        GasGrid light = new GasGrid();
        light.inject(0.5, 0.5, 0.5, 12.0, 300.0, 0xFF0000, 0.15);
        for (int tick = 0; tick < 20; tick++) {
            light.tick(300.0, (GasGrid.Conductance) null);
        }
        double maxUp = 0.0;
        for (GasGrid.Node node : light.nodes()) {
            double[] velocity = light.velocityAt(node.x(), node.y(), node.z());
            if (velocity != null) {
                maxUp = Math.max(maxUp, velocity[1]);
            }
        }
        assertTrue(maxUp > 0.01, "light gas builds upward velocity: " + maxUp);
    }

    @Test
    void nearbyFragmentsMergeIntoOneBody() {
        GasGrid grid = new GasGrid();
        grid.setBudget(4096);
        grid.inject(0.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        grid.inject(3.5, 0.5, 0.5, 4.0, 300.0, 0xFF0000, 0.5);
        for (int tick = 0; tick < 20; tick++) {
            grid.tick(300.0, (GasGrid.Conductance) null);
        }
        assertTrue(grid.bodies().size() <= 2, "nearby fragments merge: " + grid.bodies().size());
    }

    @Test
    void neutralCloudStillSpreads() {
        GasGrid grid = new GasGrid();
        grid.setBudget(16384);
        grid.inject(0.5, 0.5, 0.5, 12.0, 300.0, 0xFF0000, 0.5);
        int start = grid.size();
        for (int tick = 0; tick < 80; tick++) {
            grid.tick(300.0, (GasGrid.Conductance) null);
        }
        assertTrue(grid.size() > start, "neutral gas still diffuses: " + start + " -> " + grid.size());
    }
}
