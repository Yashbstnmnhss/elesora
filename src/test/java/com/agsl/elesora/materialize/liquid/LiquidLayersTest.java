package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidLayersTest {
    @Test
    void derivedLayersAreOrderedAndConserveVolumeAndMoles() {
        ElementTable table = table();
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.4)
                .add(mixed(0, 1), 3.0, 0.6, 1.0).cell();
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertEquals(2, layers.size());
        assertEquals(5.0, layers.stream().mapToDouble(LiquidLayers.Layer::moles).sum(),
                1.0e-9);
        assertEquals(1.0, layers.stream().mapToDouble(LiquidLayers.Layer::volume).sum(),
                1.0e-9);
        assertTrue(layers.get(0).density() >= layers.get(1).density());
        long distinct = layers.stream().flatMap(layer -> layer.species().stream())
                .distinct().count();
        assertEquals(2, distinct);
    }

    @Test
    void miscibilityUsesThePolarityGap() {
        ElementTable table = table();
        assertTrue(LiquidLayers.miscible(table, species(0, 2), species(0, 2)));
        assertTrue(LiquidLayers.miscible(table, species(0, 2), species(1, 2)));
        assertFalse(LiquidLayers.miscible(table, species(0, 2), mixed(0, 1)));
    }

    @Test
    void miscibleLayersArePairwiseMiscibleWithoutTransitiveClosure() {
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
        for (LiquidLayers.Layer layer : layers) {
            List<CompositionData> members = layer.species();
            for (int first = 0; first < members.size(); first++) {
                for (int second = first + 1; second < members.size(); second++) {
                    assertTrue(LiquidLayers.miscible(table, members.get(first),
                            members.get(second)));
                }
            }
            assertFalse(members.contains(nonpolar) && members.contains(polar));
        }
        assertEquals(3.0, layers.stream().mapToDouble(LiquidLayers.Layer::moles).sum(),
                1.0e-9);
        assertEquals(1.0, layers.stream().mapToDouble(LiquidLayers.Layer::volume).sum(),
                1.0e-9);
    }

    @Test
    void transferVolumesFollowTheSameMassSharesAsLayers() {
        ElementTable table = table();
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.4)
                .add(mixed(0, 1), 3.0, 0.6, 1.0).cell();
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertEquals(2, layers.size());
        double total = 0.0;
        for (CompositionData species : cell.moles().keySet()) {
            double share = LiquidLayers.volumeShare(table, cell, species);
            total += share;
            for (LiquidLayers.Layer layer : layers) {
                if (layer.species().contains(species)) {
                    assertEquals(layer.volume() / cell.volume(), share, 1.0e-9);
                }
            }
        }
        assertEquals(1.0, total, 1.0e-9);
    }

    @Test
    void volumeSharesUseTheMassShareForEverySpecies() {
        ElementTable table = table();
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.4)
                .add(mixed(0, 1), 3.0, 0.6, 1.0).cell();
        Map<CompositionData, Double> shares = LiquidLayers.volumeShares(table, cell);
        assertEquals(List.copyOf(cell.moles().keySet()), List.copyOf(shares.keySet()));
        double total = 0.0;
        double totalMoles = cell.totalMoles();
        boolean differsFromMoleShare = false;
        for (Map.Entry<CompositionData, Double> entry : shares.entrySet()) {
            assertEquals(LiquidLayers.volumeShare(table, cell, entry.getKey()),
                    entry.getValue(), 1.0e-12);
            total += entry.getValue();
            if (Math.abs(entry.getValue()
                    - cell.moles().get(entry.getKey()) / totalMoles) > 1.0e-6) {
                differsFromMoleShare = true;
            }
        }
        assertEquals(1.0, total, 1.0e-9);
        assertTrue(differsFromMoleShare);
    }

    @Test
    void layerAmountsKeepCanonicalOrderIndependentOfInsertion() {
        CompositionData alpha = new CompositionData("A", List.of(new ElementCount(0, 2)));
        CompositionData beta = new CompositionData("B", List.of(new ElementCount(0, 1)));
        Map<CompositionData, Double> forward = new LinkedHashMap<>();
        forward.put(alpha, 1.0);
        forward.put(beta, 2.0);
        Map<CompositionData, Double> backward = new LinkedHashMap<>();
        backward.put(beta, 2.0);
        backward.put(alpha, 1.0);
        LiquidLayers.Layer first = new LiquidLayers.Layer(List.copyOf(forward.keySet()), forward,
                3.0, 1.0, 1.0);
        LiquidLayers.Layer second = new LiquidLayers.Layer(List.copyOf(backward.keySet()), backward,
                3.0, 1.0, 1.0);
        assertEquals(List.copyOf(first.amounts().keySet()), List.copyOf(second.amounts().keySet()));
        assertEquals(List.copyOf(first.amounts().keySet()), first.species());
        assertEquals(List.of(alpha, beta), List.copyOf(first.amounts().keySet()));
    }

    @Test
    void reservoirSpeciesKeepCanonicalOrderAndFractions() {
        CompositionData alpha = new CompositionData("A", List.of(new ElementCount(0, 2)));
        CompositionData beta = new CompositionData("B", List.of(new ElementCount(0, 1)));
        Map<CompositionData, Double> forward = new LinkedHashMap<>();
        forward.put(alpha, 1.0);
        forward.put(beta, 3.0);
        Map<CompositionData, Double> backward = new LinkedHashMap<>();
        backward.put(beta, 3.0);
        backward.put(alpha, 1.0);
        ReservoirHeat.State first = new ReservoirHeat.State(1.0, 1.0, 1.0, 300.0, 1.0, 0.0,
                forward);
        ReservoirHeat.State second = new ReservoirHeat.State(1.0, 1.0, 1.0, 300.0, 1.0, 0.0,
                backward);
        assertEquals(List.copyOf(first.species().keySet()),
                List.copyOf(second.species().keySet()));
        assertEquals(List.of(alpha, beta), List.copyOf(first.species().keySet()));
        assertEquals(0.25, first.species().get(alpha), 1.0e-9);
        assertEquals(0.75, first.species().get(beta), 1.0e-9);
    }

    private static CompositionData mixed(int first, int second) {
        return new CompositionData("XY", List.of(new ElementCount(first, 1),
                new ElementCount(second, 1)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 1.0, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 9.0, 9.0, 6, 7.0,
                        List.of(), false)));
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

    private static double atanh(double value) {
        return 0.5 * Math.log((1.0 + value) / (1.0 - value));
    }
}
