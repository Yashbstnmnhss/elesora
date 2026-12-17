package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.materialize.liquid.Miscibility;
import com.agsl.elesora.materialize.liquid.PhaseDistribution;
import com.agsl.elesora.materialize.liquid.Solubility;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorLayerReachabilityTest {
    private static final double GAP = FluidRules.get().mixing().polarityGap();

    @Test
    void coarseFilterUsesAveragePolarityAndDeclaresEqualAverageInputsMiscible() {
        ElementTable table = table();
        CompositionData nonpolar = species(0, 2);
        CompositionData polar = mixed(0, 2);
        CompositionData middle = mixed(0, 1);
        Map<CompositionData, Double> layeredMoles = new LinkedHashMap<>();
        layeredMoles.put(nonpolar, 1.0);
        layeredMoles.put(polar, 1.0);
        ContentCell layered = new ContentCell(1.0, layeredMoles, 300.0);
        ContentCell uniform = new ContentCell(1.0, Map.of(middle, 2.0), 300.0);

        double layeredAverage = Solubility.mixedPolarity(table, layered.moles());
        double uniformAverage = Solubility.mixedPolarity(table, uniform.moles());
        assertEquals(layeredAverage, uniformAverage, 1.0e-9,
                "two inputs must share the exact average polarity used by the coarse filter");
        System.out.println("coarse: layeredAverage=" + layeredAverage
                + " uniformAverage=" + uniformAverage + " gapThreshold=" + GAP);

        boolean coarseVerdict = Miscibility.miscible(table, layered, uniform);
        assertTrue(coarseVerdict, "average-polarity gap must be within the coarse threshold " + GAP);
        boolean speciesVerdict = LiquidLayers.miscible(table, nonpolar, polar);
        assertFalse(speciesVerdict, "pairwise coarse filter must reject the immiscible ends");
        System.out.println("coarse: cellCell=" + coarseVerdict + " speciesPair=" + speciesVerdict);
    }

    @Test
    void finalDecisionKeepsLayeredCellSplitAndUniformCellSingle() {
        ElementTable table = table();
        CompositionData nonpolar = species(0, 2);
        CompositionData polar = mixed(0, 2);
        CompositionData middle = mixed(0, 1);
        Map<CompositionData, Double> layeredMoles = new LinkedHashMap<>();
        layeredMoles.put(nonpolar, 1.0);
        layeredMoles.put(polar, 1.0);
        ContentCell layered = new ContentCell(1.0, layeredMoles, 300.0);
        ContentCell uniform = new ContentCell(1.0, Map.of(middle, 2.0), 300.0);

        int layeredPhases = PhaseDistribution.of(table, layered).phases().size();
        int uniformPhases = PhaseDistribution.of(table, uniform).phases().size();
        int layeredSurfaces = LiquidLayers.of(table, layered).size();
        System.out.println("decision: layeredPhases=" + layeredPhases
                + " uniformPhases=" + uniformPhases + " layeredSurfaces=" + layeredSurfaces);
        assertEquals(2, layeredPhases, "equal-average layered input must resolve to two phases");
        assertEquals(1, uniformPhases, "equal-average uniform input must resolve to one phase");
        assertEquals(layeredPhases, layeredSurfaces, "LiquidLayers.of must mirror PhaseDistribution");
        assertNotEquals(layeredPhases, uniformPhases,
                "threshold miscible must not be recorded as a single coexistence solution");
    }

    @Test
    void realLayerSelectionReachesBuriedLayer() throws Exception {
        ElementTable table = table();
        CompositionData nonpolar = species(0, 2);
        CompositionData polar = mixed(0, 2);
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(nonpolar, 1.0);
        moles.put(polar, 1.0);
        ContentCell layered = new ContentCell(1.0, moles, 300.0);
        List<PhaseDistribution.Phase> phases = PhaseDistribution.of(table, layered).phases();
        int bottom = invokeLayerAt(phases, 0.0);
        int top = invokeLayerAt(phases, 1.0);
        boolean buried = bottom != top && phases.get(bottom).density() > phases.get(top).density();
        boolean distinctSpecies = phases.get(bottom).amounts().containsKey(nonpolar)
                != phases.get(top).amounts().containsKey(nonpolar);
        System.out.println("reachability: phases=" + phases.size()
                + " bottomIndex=" + bottom + " topIndex=" + top
                + " bottomDensity=" + phases.get(bottom).density()
                + " topDensity=" + phases.get(top).density()
                + " bottomSpecies=" + phases.get(bottom).signature()
                + " topSpecies=" + phases.get(top).signature());
        assertTrue(buried, "layerAt must select a distinct denser buried phase at localY=0");
        assertTrue(distinctSpecies, "buried and top phases must hold different species");

        ContentCell uniform = new ContentCell(1.0, Map.of(mixed(0, 1), 2.0), 300.0);
        List<PhaseDistribution.Phase> uniformPhases = PhaseDistribution.of(table, uniform).phases();
        int uniformBottom = invokeLayerAt(uniformPhases, 0.0);
        int uniformTop = invokeLayerAt(uniformPhases, 1.0);
        System.out.println("reachability: uniformBottom=" + uniformBottom
                + " uniformTop=" + uniformTop);
        assertEquals(uniformBottom, uniformTop,
                "uniform input must expose no buried layer at any localY");
    }

    private static int invokeLayerAt(List<PhaseDistribution.Phase> phases, double localY)
            throws Exception {
        Method method = LiquidFieldManager.class.getDeclaredMethod(
                "layerAt", List.class, double.class);
        method.setAccessible(true);
        return (Integer) method.invoke(null, phases, localY);
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 2.0, 4, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, atanh(0.4), 2.0, 6, 3.0, List.of(), false),
                new Element(2, 1, 3, "C", "c", 4, atanh(0.8), 8.0, 8, 3.0, List.of(), false)));
    }

    private static CompositionData mixed(int first, int second) {
        return new CompositionData("XY", List.of(new ElementCount(first, 1),
                new ElementCount(second, 1)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    private static double atanh(double value) {
        return 0.5 * Math.log((1.0 + value) / (1.0 - value));
    }
}
