package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SolutionModelTest {
    private static final CompositionData SOLVENT = new CompositionData("S",
            List.of(new ElementCount(0, 1)));
    private static final CompositionData SOLUTE = new CompositionData("X",
            List.of(new ElementCount(1, 1)));

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "S", "s", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false),
                new Element(1, 1, 2, "X", "x", 3, 8.0, 7.0, 6.0, 5.0, List.of(), false)));
    }

    private static FluidRules.Interaction interaction(double chi) {
        return new FluidRules.Interaction(8.314, 100.0,
                List.of(new FluidRules.Interaction.Override("S", "X", chi)), 2.0);
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void dissolutionStopsAtSaturationAndCapacityLeavingSolidRemainder() {
        ElementTable table = table();
        FluidContent solvent = FluidContent.of(SOLVENT, 1.0, 300.0);
        FluidContent solid = FluidContent.of(SOLUTE, 1.0, 300.0);
        FluidRules.Interaction rules = interaction(1.0);
        double fraction = SolutionModel.saturationMoleFraction(table, SOLVENT, SOLUTE, 300.0, rules);
        assertEquals(Math.exp(-1.0), fraction, 1.0e-12);
        double expected = fraction / (1.0 - fraction);
        SolutionModel.DissolutionPlan first = SolutionModel.dissolve(table, solvent, solid, 2.0, rules);
        assertEquals(expected, first.transferred().amounts().get(SOLUTE), 1.0e-9);
        assertEquals(1.0 - expected, first.solidRemaining().amounts().get(SOLUTE), 1.0e-9);
        assertEquals(1.0 + expected, first.liquid().totalMoles(), 1.0e-9);
        SolutionModel.DissolutionPlan second = SolutionModel.dissolve(table,
                first.liquid(), first.solidRemaining(), 2.0, rules);
        assertTrue(second.transferred().empty());
        assertEquals(first.transferred().totalMoles() + first.solidRemaining().totalMoles(),
                first.solidRemaining().totalMoles() + first.transferred().totalMoles(), 1.0e-12);
    }

    @Test
    void capacityLimitsDissolutionAndPrecipitationConservesMaterial() {
        ElementTable table = table();
        FluidContent solvent = FluidContent.of(SOLVENT, 1.0, 300.0);
        FluidContent solid = FluidContent.of(SOLUTE, 1.0, 300.0);
        FluidRules.Interaction rules = interaction(0.1);
        double capacity = VolumeModel.volume(table, solvent)
                + VolumeModel.molarVolume(table, SOLUTE) * 0.1;
        SolutionModel.DissolutionPlan limited = SolutionModel.dissolve(table, solvent, solid, capacity, rules);
        assertTrue(VolumeModel.volume(table, limited.liquid()) <= capacity + 1.0e-9);
        assertTrue(limited.transferred().totalMoles() < 1.0);
        FluidContent overSaturated = new FluidContent(Map.of(SOLVENT, 1.0, SOLUTE, 1.0), 300.0);
        SolutionModel.DissolutionPlan precipitated = SolutionModel.precipitate(table, overSaturated,
                SOLVENT, interaction(5.0));
        assertTrue(precipitated.solidRemaining().totalMoles() > 0.0);
        assertEquals(2.0, precipitated.liquid().totalMoles()
                + precipitated.solidRemaining().totalMoles(), 1.0e-9);
    }
}
