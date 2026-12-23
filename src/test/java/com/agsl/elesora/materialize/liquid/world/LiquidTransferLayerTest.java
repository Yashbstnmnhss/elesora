package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.LiquidEquilibrium;
import com.agsl.elesora.materialize.liquid.equilibrium.PhaseAllocation;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidTransferLayerTest {
    private static final CompositionData LIGHT = new CompositionData("L",
            List.of(new ElementCount(0, 1)));
    private static final CompositionData HEAVY = new CompositionData("H",
            List.of(new ElementCount(1, 1)));

    private static ElementTable table() {
        return new ElementTable(4321L, List.of(
                new Element(0, 1, 1, "L", "l", 1, 9.0, 0.05, 2.0, 0.05, List.of(), false),
                new Element(1, 1, 1, "H", "h", 1, 9.0, 200.0, 2.0, 200.0, List.of(), false)));
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void splitSkimsLeastDensePhaseBeforeUnderLayer() {
        ElementTable table = table();
        FluidContent mixed = new FluidContent(Map.of(LIGHT, 1.0, HEAVY, 1.0), 300.0);
        LiquidEquilibrium.Result equilibrium = LiquidEquilibrium.solve(table, mixed,
                FluidRules.get().v1().interaction());
        assertEquals(2, equilibrium.phases().size());
        PhaseAllocation top = equilibrium.phases().get(1);
        PhaseAllocation bottom = equilibrium.phases().get(0);
        double request = top.volume() * 0.5;
        LiquidTransfer.Split split = LiquidTransfer.split(table, mixed, request);
        assertEquals(request, VolumeModel.volume(table, split.portion()), 1.0e-9);
        assertTrue(split.portion().amounts().keySet().stream()
                .allMatch(species -> top.amounts().containsKey(species)));
        for (CompositionData species : bottom.amounts().keySet()) {
            assertEquals(0.0, split.portion().amounts().getOrDefault(species, 0.0), 1.0e-9);
        }
        assertEquals(0.5, split.remaining().amounts().getOrDefault(
                top.amounts().keySet().iterator().next(), 0.0), 1.0e-9);
        assertEquals(1.0, split.remaining().amounts().getOrDefault(
                bottom.amounts().keySet().iterator().next(), 0.0), 1.0e-9);
        double total = VolumeModel.volume(table, split.portion())
                + VolumeModel.volume(table, split.remaining());
        assertEquals(VolumeModel.volume(table, mixed), total, 1.0e-9);
    }

    @Test
    void splitDrainsWholeTopPhaseThenPartOfBottomPhase() {
        ElementTable table = table();
        FluidContent mixed = new FluidContent(Map.of(LIGHT, 1.0, HEAVY, 1.0), 300.0);
        LiquidEquilibrium.Result equilibrium = LiquidEquilibrium.solve(table, mixed,
                FluidRules.get().v1().interaction());
        PhaseAllocation top = equilibrium.phases().get(1);
        PhaseAllocation bottom = equilibrium.phases().get(0);
        double request = top.volume() + bottom.volume() * 0.25;
        LiquidTransfer.Split split = LiquidTransfer.split(table, mixed, request);
        assertEquals(request, VolumeModel.volume(table, split.portion()), 1.0e-9);
        assertEquals(2, split.portion().amounts().size());
        CompositionData bottomSpecies = bottom.amounts().keySet().iterator().next();
        CompositionData topSpecies = top.amounts().keySet().iterator().next();
        assertEquals(0.0, split.remaining().amounts().getOrDefault(topSpecies, 0.0), 1.0e-9);
        assertEquals(0.75, split.remaining().amounts().get(bottomSpecies), 1.0e-9);
    }
}
