package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LiquidLayerBudgetTest {
    @Test
    void budgetKeepsTheLargestLayersInTheirOriginalOrder() {
        List<LiquidLayers.Layer> layers = List.of(
                layer("a", 1.0), layer("b", 9.0), layer("c", 3.0), layer("d", 7.0),
                layer("e", 5.0), layer("f", 2.0), layer("g", 8.0), layer("h", 4.0),
                layer("i", 6.0), layer("j", 0.5));
        LiquidFieldManager.Budgeted budgeted = LiquidFieldManager.budgetLayers(layers, 4);
        assertEquals(4, budgeted.kept().size());
        assertEquals(6, budgeted.dropped());
        assertEquals(List.of("b", "d", "g", "i"),
                budgeted.kept().stream().map(layer -> layer.species().getFirst().formula()).toList());
        double total = layers.stream().mapToDouble(LiquidLayers.Layer::volume).sum();
        double keptVolume = budgeted.kept().stream()
                .mapToDouble(LiquidLayers.Layer::volume).sum();
        assertEquals(total, keptVolume, 1.0e-9);
        assertEquals(15.5, budgeted.droppedVolume(), 1.0e-9);
        assertEquals(15.5, budgeted.droppedMoles(), 1.0e-9);
        assertEquals(9.0 + 15.5 * 9.0 / 30.0, budgeted.kept().getFirst().volume(), 1.0e-9);
    }

    @Test
    void budgetBelowCountIsClampedToOneLayer() {
        List<LiquidLayers.Layer> layers = List.of(layer("a", 2.0), layer("b", 1.0));
        LiquidFieldManager.Budgeted budgeted = LiquidFieldManager.budgetLayers(layers, 0);
        assertEquals(1, budgeted.kept().size());
        assertEquals("a", budgeted.kept().getFirst().species().getFirst().formula());
        assertEquals(1, budgeted.dropped());
    }

    private static LiquidLayers.Layer layer(String formula, double moles) {
        CompositionData species = new CompositionData(formula, List.of(new ElementCount(0, 1)));
        return new LiquidLayers.Layer(List.of(species), Map.of(species, moles), moles, moles, 1.0);
    }
}
