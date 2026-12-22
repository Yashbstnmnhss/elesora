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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidEquilibriumTest {
    private static final CompositionData A = new CompositionData("A",
            List.of(new ElementCount(0, 1)));
    private static final CompositionData B = new CompositionData("B",
            List.of(new ElementCount(1, 1)));

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 8.0, 7.0, 6.0, 5.0, List.of(), false)));
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void miscibleSpeciesShareOnePhaseAndImmiscibleSpeciesSplit() {
        ElementTable table = table();
        FluidContent content = new FluidContent(Map.of(A, 1.0, B, 1.0), 300.0);
        FluidRules.Interaction miscible = new FluidRules.Interaction(8.314, 100.0,
                List.of(new FluidRules.Interaction.Override("A", "B", 0.5)), 2.0);
        FluidRules.Interaction immiscible = new FluidRules.Interaction(8.314, 100.0,
                List.of(new FluidRules.Interaction.Override("A", "B", 5.0)), 2.0);
        LiquidEquilibrium.Result one = LiquidEquilibrium.solve(table, content, miscible);
        assertTrue(one.evaluated());
        assertEquals(1, one.phases().size());
        assertEquals(2.0, one.totals().values().stream().mapToDouble(Double::doubleValue).sum(), 1.0e-9);
        LiquidEquilibrium.Result two = LiquidEquilibrium.solve(table, content, immiscible);
        assertTrue(two.evaluated());
        assertEquals(2, two.phases().size());
        assertEquals(2.0, two.totals().values().stream().mapToDouble(Double::doubleValue).sum(), 1.0e-9);
        assertEquals(VolumeModel.volume(table, content),
                two.phases().stream().mapToDouble(PhaseAllocation::volume).sum(), 1.0e-9);
        assertTrue(two.phases().get(0).density() >= two.phases().get(1).density());
        assertFalse(two.phases().get(0).amounts().containsKey(two.phases().get(1).amounts().keySet().iterator().next()));
    }
}
