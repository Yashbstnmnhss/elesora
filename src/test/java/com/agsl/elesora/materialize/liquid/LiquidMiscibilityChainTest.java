package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidMiscibilityChainTest {
    @Test
    void chainEndsNeverShareALayer() {
        ElementTable table = polarTable();
        CompositionData nonpolar = species(0, 2);
        CompositionData medium = mixed(0, 1);
        CompositionData polar = mixed(0, 2);
        assertTrue(LiquidLayers.miscible(table, nonpolar, medium));
        assertTrue(LiquidLayers.miscible(table, medium, polar));
        assertFalse(LiquidLayers.miscible(table, nonpolar, polar));
        ContentCell cell = ContentCell.of(nonpolar, 1.0, 0.4)
                .add(medium, 1.0, 0.3, 1.0).cell()
                .add(polar, 1.0, 0.3, 1.0).cell();
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertFalse(layers.isEmpty());
        for (LiquidLayers.Layer layer : layers) {
            assertFalse(layer.species().contains(nonpolar) && layer.species().contains(polar),
                    "immiscible ends coalesced into one layer: " + layer.species());
            assertPairwiseMiscible(table, layer);
        }
        assertEquals(3.0, layers.stream().mapToDouble(LiquidLayers.Layer::moles).sum(), 1.0e-9);
        assertEquals(cell.volume(),
                layers.stream().mapToDouble(LiquidLayers.Layer::volume).sum(), 1.0e-9);
        assertEquals(cell.moles().keySet(),
                layers.stream().flatMap(layer -> layer.species().stream())
                        .collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    @Test
    void chainEndsStayApartWhenThePolarMiddleSpeciesIsScarce() {
        ElementTable table = polarTable();
        CompositionData nonpolar = species(0, 2);
        CompositionData medium = mixed(0, 1);
        CompositionData polar = mixed(0, 2);
        ContentCell cell = ContentCell.of(polar, 5.0, 0.5)
                .add(medium, 0.01, 0.25, 1.0).cell()
                .add(nonpolar, 0.01, 0.25, 1.0).cell();
        for (LiquidLayers.Layer layer : LiquidLayers.of(table, cell)) {
            assertFalse(layer.species().contains(nonpolar) && layer.species().contains(polar),
                    "scarce bridge pulled the immiscible ends together: " + layer.species());
            assertPairwiseMiscible(table, layer);
        }
    }

    @Test
    void budgetAssignmentKeepsEveryLayerPairwiseMiscible() {
        ElementTable table = manyElementTable();
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        int index = 0;
        for (int first = 0; first < table.elements().size(); first++) {
            for (int second = first; second < table.elements().size(); second++) {
                moles.put(pair(table, first, second), 1.0 + index);
                index++;
            }
        }
        assertTrue(moles.size() > LiquidLayers.DEFAULT_SPECIES_BUDGET);
        ContentCell cell = new ContentCell(1.0, moles, 300.0);
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertFalse(layers.isEmpty());
        Set<CompositionData> seen = new LinkedHashSet<>();
        for (LiquidLayers.Layer layer : layers) {
            assertPairwiseMiscible(table, layer);
            for (CompositionData species : layer.species()) {
                assertTrue(seen.add(species), "species in more than one layer: " + species);
                assertTrue(layer.amounts().get(species) > 0.0);
            }
        }
        assertEquals(cell.moles().keySet(), seen);
        assertEquals(cell.totalMoles(),
                layers.stream().mapToDouble(LiquidLayers.Layer::moles).sum(), 1.0e-9);
        assertEquals(cell.volume(),
                layers.stream().mapToDouble(LiquidLayers.Layer::volume).sum(), 1.0e-9);
    }

    private static void assertPairwiseMiscible(ElementTable table, LiquidLayers.Layer layer) {
        List<CompositionData> members = layer.species();
        for (int first = 0; first < members.size(); first++) {
            for (int second = first + 1; second < members.size(); second++) {
                assertTrue(LiquidLayers.miscible(table, members.get(first), members.get(second)),
                        "layer mixes immiscible " + members.get(first) + " and "
                                + members.get(second));
            }
        }
    }

    private static CompositionData pair(ElementTable table, int first, int second) {
        if (first == second) {
            return species(first, 2);
        }
        return new CompositionData(
                table.at(first).symbol() + table.at(second).symbol(),
                List.of(new ElementCount(first, 1), new ElementCount(second, 1)));
    }

    private static CompositionData mixed(int first, int second) {
        return new CompositionData("XY", List.of(new ElementCount(first, 1),
                new ElementCount(second, 1)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    private static ElementTable polarTable() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, atanh(0.4), 2.0, 6, 3.0,
                        List.of(), false),
                new Element(2, 1, 3, "C", "c", 4, atanh(0.8), 2.0, 8, 3.0,
                        List.of(), false)));
    }

    private static ElementTable manyElementTable() {
        List<Element> elements = new ArrayList<>();
        for (int index = 0; index < 8; index++) {
            elements.add(new Element(index, 1, index + 1, "E" + index, "e" + index,
                    1 + index % 4, index / 7.0, 1.0 + index, 2.0 + index, 3.0 + index,
                    List.of(), false));
        }
        return new ElementTable(9876L, List.copyOf(elements));
    }

    private static double atanh(double value) {
        return 0.5 * Math.log((1.0 + value) / (1.0 - value));
    }
}
