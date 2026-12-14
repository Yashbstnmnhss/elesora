package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatConductionTest {
    @Test
    void exchangeConservesHeatAndMovesTowardEquilibrium() {
        ElementTable table = table();
        ContentCell first = ContentCell.of(species(0, 2), 1.0, 0.5, 300.0);
        ContentCell second = ContentCell.of(species(1, 2), 2.0, 0.5, 500.0);
        double before = heat(table, first) + heat(table, second);
        HeatConduction.Pair pair = HeatConduction.exchange(table, first, second, 0.5);
        double after = heat(table, pair.first()) + heat(table, pair.second());
        assertEquals(before, after, 1.0e-9);
        assertTrue(pair.first().temperature() > first.temperature());
        assertTrue(pair.second().temperature() < second.temperature());
    }

    @Test
    void equalTemperatureDoesNothing() {
        ElementTable table = table();
        ContentCell first = ContentCell.of(species(0, 2), 1.0, 0.5, 320.0);
        ContentCell second = ContentCell.of(species(1, 2), 1.0, 0.5, 320.0);
        HeatConduction.Pair pair = HeatConduction.exchange(table, first, second, 0.25);
        assertEquals(320.0, pair.first().temperature(), 1.0e-9);
        assertEquals(320.0, pair.second().temperature(), 1.0e-9);
    }

    private static double heat(ElementTable table, ContentCell cell) {
        return HeatCapacity.of(table, cell) * cell.temperature();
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
