package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThermalModelTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 8.0, 7.0, 6.0, 5.0, List.of(), false)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("S" + element, List.of(new ElementCount(element, count)));
    }

    @Test
    void mixingConservesSensibleHeatAndSpecies() {
        ElementTable table = table();
        CompositionData first = species(0, 1);
        CompositionData second = species(1, 4);
        FluidContent hot = FluidContent.of(first, 2.0, 380.0);
        FluidContent cold = FluidContent.of(second, 1.0, 290.0);
        double before = ThermalModel.sensibleHeat(table, hot) + ThermalModel.sensibleHeat(table, cold);
        FluidContent mixed = ThermalModel.mix(table, hot, cold);
        double after = ThermalModel.sensibleHeat(table, mixed);
        assertEquals(before, after, 1.0e-6);
        assertEquals(3.0, mixed.totalMoles(), 1.0e-9);
        assertTrue(mixed.temperature() > 290.0 && mixed.temperature() < 380.0);
        assertTrue(ThermalModel.capacity(table, second) > ThermalModel.capacity(table, first));
    }

    @Test
    void emptyInputsKeepTheOtherTemperature() {
        ElementTable table = table();
        CompositionData first = species(0, 1);
        FluidContent hot = FluidContent.of(first, 1.0, 350.0);
        assertEquals(hot.temperature(), ThermalModel.mix(table, hot, FluidContent.EMPTY).temperature(), 1.0e-9);
        assertEquals(hot.temperature(), ThermalModel.mix(table, FluidContent.EMPTY, hot).temperature(), 1.0e-9);
    }
}
