package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtractionReactionTest {
    private static final FluidRules ORIGINAL_FLUID = FluidRules.get();
    private static final ExtractionRules ORIGINAL_EXTRACTION = ExtractionRules.Holder.get();
    private static final ResourceLocation A = ResourceLocation.parse("elesora:test_extract_a");
    private static final ResourceLocation B = ResourceLocation.parse("elesora:test_extract_b");

    @AfterEach
    void restore() {
        FluidRules.set(ORIGINAL_FLUID);
        ExtractionRules.Holder.set(ORIGINAL_EXTRACTION);
        CompositionStore.clear();
        LiquidReaction.missingWarned().clear();
    }

    @Test
    void retainedProductStallsReactionUntilProductPhaseIsDrained() {
        ElementTable table = table();
        List<ElementCount> countsA = List.of(new ElementCount(0, 2));
        List<ElementCount> countsB = List.of(new ElementCount(2, 2));
        CompositionStore.put(A, countsA);
        CompositionStore.put(B, countsB);
        CompositionData first = new CompositionData("A2", countsA);
        CompositionData second = new CompositionData("C2", countsB);
        List<ElementCount> combined = new ArrayList<>(countsA);
        combined.addAll(countsB);
        GasSubstance substance = GasSubstance.of(table, combined);
        CompositionData product = new CompositionData(substance.formula(), substance.counts());

        FluidRules.set(retainAnchor());
        ExtractionRules.Holder.set(new ExtractionRules(0.2, 1.0, 2.0));
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(first, 10.0);
        moles.put(second, 10.0);
        ContentCell cell = new ContentCell(1.0, moles, 300.0);

        List<Double> productSeries = new ArrayList<>();
        for (int step = 0; step < 12; step++) {
            cell = LiquidReaction.react(null, null, cell, table);
            productSeries.add(cell.moles().getOrDefault(product, 0.0));
        }
        double stallWindow = productSeries.get(productSeries.size() - 1)
                - productSeries.get(productSeries.size() - 4);
        assertTrue(stallWindow < 0.01,
                "reaction must stall as product accumulates: " + productSeries);
        assertTrue(productSeries.get(productSeries.size() - 1)
                > productSeries.get(0), "product builds up before the stall");
        double stalled = productSeries.get(productSeries.size() - 1);
        double reactantsBefore = cell.moles().getOrDefault(first, 0.0)
                + cell.moles().getOrDefault(second, 0.0);

        cell = cell.remove(product, stalled);
        assertEquals(0.0, cell.moles().getOrDefault(product, 0.0), 1.0e-9);
        ContentCell resumed = LiquidReaction.react(null, null, cell, table);
        double reactantsAfter = resumed.moles().getOrDefault(first, 0.0)
                + resumed.moles().getOrDefault(second, 0.0);
        assertTrue(reactantsAfter < reactantsBefore - 1.0e-9,
                "reaction must resume after the product phase is drained: "
                        + reactantsBefore + " -> " + reactantsAfter);
        assertTrue(resumed.moles().getOrDefault(product, 0.0) > 1.0e-9);
    }

    @Test
    void retainedProductConservesEveryElement() {
        ElementTable table = table();
        List<ElementCount> countsA = List.of(new ElementCount(0, 2));
        List<ElementCount> countsB = List.of(new ElementCount(2, 2));
        CompositionStore.put(A, countsA);
        CompositionStore.put(B, countsB);
        CompositionData first = new CompositionData("A2", countsA);
        CompositionData second = new CompositionData("C2", countsB);
        FluidRules.set(retainAnchor());
        ExtractionRules.Holder.set(new ExtractionRules(0.2, 1.0, 2.0));
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(first, 10.0);
        moles.put(second, 10.0);
        ContentCell cell = new ContentCell(1.0, moles, 300.0);
        List<ElementCount> before = ContentCell.mixture(cell.moles());
        ContentCell after = LiquidReaction.react(null, null, cell, table);
        assertEquals(before, ContentCell.mixture(after.moles()));
    }

    private static LiquidLayers.Layer layer(CompositionData species, double n) {
        return new LiquidLayers.Layer(List.of(species), Map.of(species, n), n, 0.25, 1.0);
    }

    @Test
    void inaccessibleInventoryCannotFeedAnInterface() {
        CompositionData a = new CompositionData("A", List.of(new ElementCount(0, 1)));
        CompositionData b = new CompositionData("B", List.of(new ElementCount(1, 1)));
        CompositionData c = new CompositionData("C", List.of(new ElementCount(2, 1)));
        CompositionStore.put(A, a.counts());
        CompositionStore.put(B, b.counts());
        FluidRules.set(withAnchors(List.of(new FluidRules.ReactionAnchor(A.toString(), B.toString(),
                "hard", 0.0, 1.0, 1.0, "a", true))));
        ContentCell cell = new ContentCell(1.0, Map.of(a, 10.0, b, 10.0, c, 1.0), 300.0);
        ContentCell result = LiquidReaction.reactLayers(null, null, cell, table(),
                List.of(layer(a, 9.75), layer(c, 1), layer(a, 0.25), layer(b, 10)));
        assertEquals(9.75, result.moles().get(a), 1e-9);
        assertEquals(cell.atomMoles(), result.atomMoles());
        assertEquals(cell, LiquidReaction.reactLayers(null, null, cell, table(),
                List.of(layer(a, 10), layer(c, 1), layer(b, 10))));
    }

    @Test
    void opposingInterfacesShareCentralInventoryRegardlessOfRuleOrder() {
        ResourceLocation third = ResourceLocation.parse("elesora:test_extract_c");
        CompositionData a = new CompositionData("A", List.of(new ElementCount(0, 1)));
        CompositionData b = new CompositionData("B", List.of(new ElementCount(1, 1)));
        CompositionData c = new CompositionData("C", List.of(new ElementCount(2, 1)));
        CompositionStore.put(A, a.counts());
        CompositionStore.put(B, b.counts());
        CompositionStore.put(third, c.counts());
        var anchors = List.of(new FluidRules.ReactionAnchor(A.toString(), B.toString(),
                "hard", 0.0, 1.0, 1.0, "a", true), new FluidRules.ReactionAnchor(third.toString(),
                B.toString(), "hard", 0.0, 1.0, 1.0, "a", true));
        ContentCell cell = new ContentCell(1.0, Map.of(a, 1.0, b, 1.0, c, 1.0), 300.0);
        var layers = List.of(layer(a, 1), layer(b, 1), layer(c, 1));
        FluidRules.set(withAnchors(anchors));
        ContentCell result = LiquidReaction.reactLayers(null, null, cell, table(), layers);
        assertEquals(0.5, result.moles().get(a), 1e-9);
        assertEquals(0.5, result.moles().get(c), 1e-9);
        assertEquals(cell.atomMoles(), result.atomMoles());
        FluidRules.set(withAnchors(anchors.reversed()));
        assertEquals(result.moles(), LiquidReaction.reactLayers(null, null, cell, table(), layers).moles());
        var vapor = new FluidRules.ReactionAnchor(third.toString(), B.toString(),
                "hard", 0.0, 1.0, 1.0, "b", false);
        FluidRules.set(withAnchors(List.of(vapor, anchors.getFirst())));
        ContentCell mixed = LiquidReaction.reactLayers(null, null, cell, table(), layers);
        assertEquals(0.5, mixed.moles().get(a), 1e-9);
        assertEquals(1.0, mixed.moles().get(c), 1e-9);
        assertEquals(0.0, mixed.moles().getOrDefault(b, 0.0), 1e-9);
        assertEquals(1.0 - LiquidLayers.volumeShare(table(), cell, b) / 2, mixed.volume(), 1e-9);
        FluidRules.set(withAnchors(List.of(anchors.getFirst(), vapor)));
        assertEquals(mixed, LiquidReaction.reactLayers(null, null, cell, table(), layers));
        FluidRules.set(withAnchors(List.of(new FluidRules.ReactionAnchor(third.toString(), B.toString(),
                "hard", 0.0, 1.0, 1.0, "b", false, true))));
        assertEquals(cell, LiquidReaction.reactLayers(null, null, cell, table(), layers));
        var reverse = new FluidRules.ReactionAnchor(A.toString(), B.toString(),
                "hard", 0.0, 0.75, 0.75, "a", false, true);
        FluidRules.set(withAnchors(List.of(reverse, vapor)));
        double[] full = {1, 1, 1};
        ContentCell two = LiquidReaction.reactLayers(null, null, cell, table(), layers, Map.of(b, full, c, full));
        assertEquals(0.25, two.moles().get(a), 1e-9);
        var partial = LiquidReaction.reactLayers(null, null, cell, table(), layers,
                Map.of(b, new double[]{0.5, 0, 0}));
        assertEquals(0.625, partial.moles().get(a), 1e-9);
        assertEquals(0.0, two.moles().getOrDefault(b, 0.0), 1e-9);
        FluidRules.set(withAnchors(List.of(vapor, reverse)));
        assertEquals(two, LiquidReaction.reactLayers(null, null, cell, table(), layers, Map.of(c, full, b, full)));
        FluidRules.set(withAnchors(List.of(anchors.getFirst(), vapor)));
        assertEquals(mixed, LiquidReaction.reactLayers(null, null, cell, table(), layers, Map.of(c, full)));
        FluidRules.set(withAnchors(List.of(new FluidRules.ReactionAnchor(A.toString(), B.toString(),
                "hard", 0.0, 0.5, 0.5, "a", true))));
        ContentCell split = new ContentCell(1.0, Map.of(a, 2.0, b, 1.0), 300.0);
        assertEquals(0.5, LiquidReaction.reactLayers(null, null, split, table(),
                List.of(layer(a, 1), layer(b, 1), layer(a, 1))).moles().get(b), 1e-9);
    }

    private static FluidRules retainAnchor() {
        return withAnchors(List.of(new FluidRules.ReactionAnchor(A.toString(), B.toString(), "hard",
                24.0, 0.5, 0.5, "a", true)));
    }

    private static FluidRules withAnchors(List<FluidRules.ReactionAnchor> anchors) {
        FluidRules original = FluidRules.get();
        return new FluidRules(original.axes(), original.flow(), original.motion(),
                original.buoyancy(), original.fall(), original.canSwim(), original.canDrown(),
                original.anchors(), original.sounds(), original.effects(), original.evaporation(),
                original.condensation(), original.phase(),
                anchors,
                original.mixing(), original.immersion());
    }

    private static ElementTable table() {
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
