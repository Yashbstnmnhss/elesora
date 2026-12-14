package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatCapacityTest {
    @Test
    void mixingUsesHeatCapacityWeights() {
        assertEquals(375.0, HeatCapacity.mix(300.0, 10.0, 400.0, 30.0), 1.0e-9);
        assertEquals(350.0, HeatCapacity.mix(300.0, 10.0, 400.0, 10.0), 1.0e-9);
        assertEquals(350.0, HeatCapacity.mix(300.0, 0.0, 400.0, 0.0), 1.0e-9);
    }

    @Test
    void capacityGrowsWithMassAndEnergy() {
        ElementTable table = table();
        CompositionData light = species(0, 1);
        CompositionData heavy = species(1, 4);
        assertTrue(HeatCapacity.of(table, heavy) > HeatCapacity.of(table, light));
    }

    @Test
    void gasCapacityIsFourTimesSmallerThanLiquid() {
        ElementTable table = table();
        CompositionData species = species(0, 2);
        double liquid = HeatCapacity.of(table, species.counts(), "liquid");
        double gas = HeatCapacity.of(table, species.counts(), "gas");
        assertTrue(liquid > 0.0);
        assertEquals(liquid / 4.0, gas, 1.0e-9);
    }

    @Test
    void cellsCarryAndRelaxTemperature() {
        CompositionData species = species(0, 2);
        ContentCell hot = ContentCell.of(species, 2.0, 1.0, 400.0);
        assertEquals(400.0, hot.temperature(), 1.0e-9);
        assertEquals(350.0, hot.relaxTo(300.0, 0.5).temperature(), 1.0e-9);
        assertEquals(1.0, hot.remove(0.5).temperature() == 400.0 ? 1.0 : 0.0, 1.0e-9);
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 5, 9.0, 6, 7.0,
                        List.of(), false)));
    }
}
