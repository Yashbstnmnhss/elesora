package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidArtifactGuardTest {
    private static final double EPSILON = 1.0e-6;

    @Test
    void curatedCellsNeverRenderALayerWithoutFormulaOrVolume() {
        ElementTable table = manyElementTable();
        List<ContentCell> cells = new ArrayList<>();
        cells.add(ContentCell.of(species(0, 2), 2.0, 0.4));
        cells.add(ContentCell.of(species(0, 2), 2.0, 0.4)
                .add(species(1, 3), 3.0, 0.6, 1.0).cell());
        cells.add(ContentCell.of(pair(table, 0, 1), 2.0, 0.5)
                .add(pair(table, 6, 7), 2.0, 0.5, 1.0).cell());
        cells.add(ContentCell.of(pair(table, 0, 7), 1.0, 0.4)
                .add(pair(table, 0, 1), 1.0, 0.3, 1.0).cell()
                .add(pair(table, 1, 7), 1.0, 0.3, 1.0).cell());
        Map<CompositionData, Double> crowded = new LinkedHashMap<>();
        int index = 0;
        for (int first = 0; first < table.elements().size(); first++) {
            for (int second = first; second < table.elements().size(); second++) {
                crowded.put(pair(table, first, second), 0.5 + index);
                index++;
            }
        }
        cells.add(new ContentCell(1.0, crowded, 300.0));
        for (ContentCell cell : cells) {
            assertRenderable(table, cell);
        }
    }

    @Test
    void randomCellsNeverRenderALayerWithoutFormulaOrVolume() {
        ElementTable table = manyElementTable();
        Random random = new Random(20261215L);
        for (int round = 0; round < 200; round++) {
            Map<CompositionData, Double> moles = new LinkedHashMap<>();
            int size = 1 + random.nextInt(10);
            while (moles.size() < size) {
                int first = random.nextInt(table.elements().size());
                int second = random.nextInt(table.elements().size());
                CompositionData species = pair(table, Math.min(first, second),
                        Math.max(first, second));
                moles.put(species, 0.5 + random.nextDouble() * 9.5);
            }
            ContentCell cell = new ContentCell(0.01 + random.nextDouble() * 0.99, moles,
                    250.0 + random.nextDouble() * 800.0);
            assertRenderable(table, cell);
        }
    }

    @Test
    void layerBudgetKeepsEverySpeciesWithVolume() {
        ElementTable table = manyElementTable();
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        int index = 0;
        for (int first = 0; first < table.elements().size(); first++) {
            for (int second = first; second < table.elements().size(); second++) {
                moles.put(pair(table, first, second), 0.5 + index);
                index++;
            }
        }
        ContentCell cell = new ContentCell(1.0, moles, 300.0);
        LiquidFieldManager.Budgeted budgeted = LiquidFieldManager.budgetLayers(
                LiquidLayers.of(table, cell), 1);
        assertEquals(1, budgeted.kept().size());
        assertTrue(budgeted.dropped() > 0);
        double volume = 0.0;
        for (LiquidLayers.Layer layer : budgeted.kept()) {
            for (CompositionData species : layer.species()) {
                assertTrue(layer.amounts().get(species) > 0.0);
                assertTrue(LiquidLayers.volumeShare(table, cell, species) > 0.0,
                        "species without volume reached a layer: " + species);
            }
            volume += layer.volume();
        }
        assertEquals(cell.volume(), volume, EPSILON);
    }

    @Test
    void smallMoleCellKeepsItsFormula() {
        ElementTable table = manyElementTable();
        ContentCell cell = ContentCell.of(pair(table, 3, 5), 0.001, 0.001);
        assertFalse(cell.empty());
        assertFalse(GasSubstance.of(table, cell.mixture()).formula().isEmpty(),
                "mixture() rounded a sub-half-atom amount away: " + cell.moles());
    }

    @Test
    void cellHoldingAnEmptySpeciesNeverLayersIntoAnEmptyFormula() {
        ContentCell cell = new ContentCell(1.0, Map.of(CompositionData.EMPTY, 1.0), 300.0);
        assertFalse(cell.moles().keySet().stream().anyMatch(CompositionData::empty),
                "ContentCell kept an empty species: " + cell.moles());
    }

    private static void assertRenderable(ElementTable table, ContentCell cell) {
        if (cell.empty()) {
            return;
        }
        assertFalse(cell.moles().isEmpty(), "cell has volume but no moles");
        String formula = GasSubstance.of(table, cell.mixture()).formula();
        assertFalse(formula.isEmpty(), "cell renders without a formula: " + cell.moles());
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertFalse(layers.isEmpty(), "non-empty cell has no layers: " + cell.moles());
        Map<CompositionData, Double> totals = new LinkedHashMap<>();
        double volume = 0.0;
        double moles = 0.0;
        for (LiquidLayers.Layer layer : layers) {
            assertFalse(layer.species().isEmpty(), "layer without species");
            for (CompositionData species : layer.species()) {
                totals.merge(species, layer.amounts().get(species), Double::sum);
                if (cell.fractions().get(species) >= ExtractionRules.Holder.get().mediumFraction()) {
                    assertEquals(cell.moles().get(species), layer.amounts().get(species), EPSILON);
                }
                assertTrue(layer.amounts().get(species) > 0.0,
                        "layer carries a non-positive amount: " + species);
                assertTrue(LiquidLayers.volumeShare(table, cell, species) > 0.0,
                        "species without volume: " + species);
                assertFalse(species.formula().isEmpty(),
                        "layer species has an empty formula: " + species);
            }
            volume += layer.volume();
            moles += layer.moles();
        }
        assertEquals(cell.volume(), volume, EPSILON);
        assertEquals(cell.totalMoles(), moles, EPSILON);
        assertEquals(cell.moles().keySet(), totals.keySet());
        cell.moles().forEach((species, expected) -> assertEquals(expected, totals.get(species), EPSILON));
    }

    private static CompositionData pair(ElementTable table, int first, int second) {
        if (first == second) {
            return species(first, 1 + first % 3);
        }
        return new CompositionData(
                table.at(first).symbol() + table.at(second).symbol(),
                List.of(new ElementCount(first, 1), new ElementCount(second, 1)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("X" + element, List.of(new ElementCount(element, count)));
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
}
