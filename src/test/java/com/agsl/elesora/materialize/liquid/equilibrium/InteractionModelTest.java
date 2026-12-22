package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InteractionModelTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 8.0, 7.0, 6.0, 5.0, List.of(), false)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("I" + element, List.of(new ElementCount(element, count)));
    }

    @Test
    void defaultChiFollowsHildebrandAndTemperature() {
        ElementTable table = table();
        CompositionData first = species(0, 2);
        CompositionData second = species(1, 1);
        FluidRules.Interaction rules = FluidRules.Interaction.DEFAULT;
        double cold = InteractionModel.chi(table, first, second, 300.0, rules);
        double hot = InteractionModel.chi(table, first, second, 600.0, rules);
        assertEquals(cold, InteractionModel.chi(table, second, first, 300.0, rules), 1.0e-12);
        assertTrue(cold > 0.0);
        assertEquals(cold / 2.0, hot, 1.0e-12);
    }

    @Test
    void calibrationOverridesTakePrecedenceSymmetrically() {
        ElementTable table = table();
        CompositionData first = species(0, 2);
        CompositionData second = species(1, 1);
        FluidRules.Interaction rules = new FluidRules.Interaction(8.314, 100.0, List.of(
                new FluidRules.Interaction.Override(first.formula(), second.formula(), 0.5),
                new FluidRules.Interaction.Override(first.formula(), second.formula(), 9.0)));
        assertEquals(0.5, InteractionModel.chi(table, first, second, 300.0, rules), 1.0e-12);
        assertEquals(0.5, InteractionModel.chi(table, second, first, 300.0, rules), 1.0e-12);
    }
}
