package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtractionReactionTest {
    private static final FluidRules ORIGINAL_FLUID = FluidRules.get();
    private static final ExtractionRules ORIGINAL_EXTRACTION = ExtractionRules.Holder.get();
    private static final ResourceLocation A = ResourceLocation.parse("elesora:test_extract_a");
    private static final ResourceLocation B = ResourceLocation.parse("elesora:test_extract_b");
    private static final ResourceLocation C = ResourceLocation.parse("elesora:test_extract_c");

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

    @Test
    void phaseDistributionDrivesTwoSidedVaporizationAcrossRuleOrders() {
        ElementTable table = table();
        List<ElementCount> nonpolarCounts = List.of(new ElementCount(0, 2));
        List<ElementCount> polarCounts = List.of(new ElementCount(1, 1), new ElementCount(2, 1));
        CompositionStore.put(A, nonpolarCounts);
        CompositionStore.put(B, polarCounts);
        CompositionData nonpolar = new CompositionData("A2", nonpolarCounts);
        CompositionData polar = new CompositionData("BC", polarCounts);
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(nonpolar, 4.0);
        moles.put(polar, 4.0);
        ContentCell before = new ContentCell(1.0, moles, 300.0);
        PhaseDistribution.Result distribution = PhaseDistribution.of(table, before);
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, before);
        assertEquals(2, distribution.phases().size());
        assertEquals(distribution.phases().size(), layers.size());
        for (int index = 0; index < distribution.phases().size(); index++) {
            PhaseDistribution.Phase phase = distribution.phases().get(index);
            assertFalse(phase.amounts().containsKey(nonpolar) && phase.amounts().containsKey(polar));
            assertEquals(phase.amounts(), layers.get(index).amounts());
            System.out.println("H1-EXTRACT-PHASE|vapor|layer=" + index + "|amounts=" + phase.amounts());
        }
        var vaporA = new FluidRules.ReactionAnchor(A.toString(), B.toString(), "hard",
                0.0, 1.0, 1.0, "a", false);
        var vaporB = new FluidRules.ReactionAnchor(A.toString(), B.toString(), "hard",
                0.0, 1.0, 1.0, "b", false);
        FluidRules.set(withAnchors(List.of(vaporA, vaporB)));
        ContentCell forward = LiquidReaction.react(null, null, before, table);
        FluidRules.set(withAnchors(List.of(vaporB, vaporA)));
        ContentCell reverse = LiquidReaction.react(null, null, before, table);
        assertEquals(forward, reverse);
        assertEquals(0.0, forward.moles().getOrDefault(nonpolar, 0.0), 1.0e-9);
        assertEquals(0.0, forward.moles().getOrDefault(polar, 0.0), 1.0e-9);
        assertTrue(forward.empty());
        assertEquals(0.0, forward.volume(), 1.0e-9);
        Map<CompositionData, Double> gasIncrease = vaporized(before, forward);
        assertEquals(4.0, gasIncrease.get(nonpolar), 1.0e-9);
        assertEquals(4.0, gasIncrease.get(polar), 1.0e-9);
        assertAtomsBalanced(before, forward, gasIncrease);
        System.out.println("H1-EXTRACT-PHASE|vapor|beforeAtoms=" + before.atomMoles()
                + "|afterAtoms=" + forward.atomMoles() + "|gasIncrease=" + gasIncrease);
    }

    @Test
    void phaseDistributionDrivesSameSpeciesDimerAcrossPartitionedLayers() {
        ElementTable table = table();
        List<ElementCount> nonpolarCounts = List.of(new ElementCount(0, 2));
        List<ElementCount> polarCounts = List.of(new ElementCount(1, 1), new ElementCount(2, 1));
        List<ElementCount> soluteCounts = List.of(new ElementCount(0, 1), new ElementCount(1, 1));
        CompositionStore.put(A, nonpolarCounts);
        CompositionStore.put(B, polarCounts);
        CompositionStore.put(C, soluteCounts);
        CompositionData nonpolar = new CompositionData("A2", nonpolarCounts);
        CompositionData polar = new CompositionData("BC", polarCounts);
        CompositionData solute = new CompositionData("AB", soluteCounts);
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(nonpolar, 4.0);
        moles.put(polar, 4.0);
        moles.put(solute, 1.0);
        ContentCell before = new ContentCell(1.0, moles, 300.0);
        PhaseDistribution.Result distribution = PhaseDistribution.of(table, before);
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, before);
        assertEquals(2, distribution.phases().size());
        assertEquals(distribution.phases().size(), layers.size());
        double partitioned = 0.0;
        int soluteLayers = 0;
        for (int index = 0; index < distribution.phases().size(); index++) {
            PhaseDistribution.Phase phase = distribution.phases().get(index);
            assertEquals(phase.amounts(), layers.get(index).amounts());
            double portion = phase.amounts().getOrDefault(solute, 0.0);
            if (portion > 1.0e-6) {
                soluteLayers++;
            }
            partitioned += portion;
            System.out.println("H1-EXTRACT-PHASE|dimer|layer=" + index + "|amounts=" + phase.amounts());
        }
        assertEquals(2, soluteLayers);
        assertEquals(1.0, partitioned, 1.0e-9);
        var dimerization = new FluidRules.ReactionAnchor(C.toString(), C.toString(), "hard",
                0.0, 1.0, 1.0, "a", true);
        FluidRules.set(withAnchors(List.of(dimerization)));
        ContentCell after = LiquidReaction.react(null, null, before, table);
        List<ElementCount> doubled = new ArrayList<>(soluteCounts);
        doubled.addAll(soluteCounts);
        GasSubstance substance = GasSubstance.of(table, doubled);
        CompositionData dimer = new CompositionData(substance.formula(), substance.counts());
        assertEquals(0.0, after.moles().getOrDefault(solute, 0.0), 1.0e-9);
        assertEquals(0.5, after.moles().getOrDefault(dimer, 0.0), 1.0e-9);
        assertEquals(4.0, after.moles().getOrDefault(nonpolar, 0.0), 1.0e-9);
        assertEquals(4.0, after.moles().getOrDefault(polar, 0.0), 1.0e-9);
        assertEquals(before.volume(), after.volume(), 1.0e-9);
        assertAtomsBalanced(before, after, Map.of());
        System.out.println("H1-EXTRACT-PHASE|dimer|beforeAtoms=" + before.atomMoles()
                + "|afterAtoms=" + after.atomMoles() + "|gasIncrease=" + Map.of());
    }

    private static Map<CompositionData, Double> vaporized(ContentCell before, ContentCell after) {
        Map<CompositionData, Double> moved = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : before.moles().entrySet()) {
            double remaining = after.moles().getOrDefault(entry.getKey(), 0.0);
            double amount = entry.getValue() - remaining;
            if (amount > 1.0e-12) {
                moved.put(entry.getKey(), amount);
            }
        }
        return moved;
    }

    private static void assertAtomsBalanced(ContentCell before, ContentCell after,
                                            Map<CompositionData, Double> gasIncrease) {
        Map<ElementVariantKey, Double> beforeAtoms = before.atomMoles();
        Map<ElementVariantKey, Double> afterAtoms = after.atomMoles();
        Map<ElementVariantKey, Double> gasAtoms = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : gasIncrease.entrySet()) {
            for (ElementCount atom : entry.getKey().counts()) {
                gasAtoms.merge(ElementVariantKey.of(atom), atom.count() * entry.getValue(), Double::sum);
            }
        }
        TreeSet<ElementVariantKey> keys = new TreeSet<>();
        keys.addAll(beforeAtoms.keySet());
        keys.addAll(afterAtoms.keySet());
        keys.addAll(gasAtoms.keySet());
        for (ElementVariantKey key : keys) {
            double expected = beforeAtoms.getOrDefault(key, 0.0);
            double actual = afterAtoms.getOrDefault(key, 0.0) + gasAtoms.getOrDefault(key, 0.0);
            assertEquals(expected, actual, Math.max(1.0e-12, Math.abs(expected) * 1.0e-9),
                    "atom balance for " + key);
        }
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
