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

    private static FluidRules retainAnchor() {
        FluidRules original = FluidRules.get();
        return new FluidRules(original.axes(), original.flow(), original.motion(),
                original.buoyancy(), original.fall(), original.canSwim(), original.canDrown(),
                original.anchors(), original.sounds(), original.effects(), original.evaporation(),
                original.condensation(), original.phase(),
                List.of(new FluidRules.ReactionAnchor(A.toString(), B.toString(), "hard",
                        24.0, 0.5, 0.5, "a", true)),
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
