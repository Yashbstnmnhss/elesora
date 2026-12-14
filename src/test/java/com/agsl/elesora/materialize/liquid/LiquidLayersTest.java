package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidLayersTest {
    @Test
    void derivedLayersAreOrderedAndConserveVolumeAndMoles() {
        ElementTable table = table();
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.4)
                .add(species(1, 2), 3.0, 0.6, 1.0).cell();
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertEquals(2, layers.size());
        assertEquals(5.0, layers.stream().mapToDouble(LiquidLayers.Layer::moles).sum(),
                1.0e-9);
        assertEquals(1.0, layers.stream().mapToDouble(LiquidLayers.Layer::volume).sum(),
                1.0e-9);
        assertTrue(layers.get(0).density() >= layers.get(1).density());
        assertTrue(layers.get(0).amounts().containsKey(species(1, 2)));
    }

    @Test
    void miscibilityUsesTheDensityGap() {
        ElementTable table = table();
        assertTrue(LiquidLayers.miscible(table, species(0, 2), species(0, 2)));
        assertFalse(LiquidLayers.miscible(table, species(0, 2), species(1, 2)));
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
