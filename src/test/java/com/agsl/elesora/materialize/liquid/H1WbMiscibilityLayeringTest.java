package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.serialization.RuleDefaults;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbMiscibilityLayeringTest {
    private static final double TOLERANCE = 1.0e-9;
    private static final FluidRules FLUID_DATA = RuleDefaults.load(
            "data/elesora/rules/fluid.json", FluidRules.CODEC);
    private static final ReservoirRules RESERVOIR_DATA = RuleDefaults.load(
            "data/elesora/rules/reservoir.json", ReservoirRules.CODEC);
    private static final ExtractionRules EXTRACTION_DATA = RuleDefaults.load(
            "data/elesora/rules/extraction.json", ExtractionRules.CODEC);

    private FluidRules fluidBefore;
    private ReservoirRules reservoirBefore;
    private ExtractionRules extractionBefore;

    @BeforeEach
    void applyShippedRules() {
        fluidBefore = FluidRules.get();
        reservoirBefore = ReservoirRules.Holder.get();
        extractionBefore = ExtractionRules.Holder.get();
        FluidRules.set(FLUID_DATA);
        ReservoirRules.Holder.set(RESERVOIR_DATA);
        ExtractionRules.Holder.set(EXTRACTION_DATA);
        LiquidCalibration.reset();
    }

    @AfterEach
    void restoreRules() {
        FluidRules.set(fluidBefore);
        ReservoirRules.Holder.set(reservoirBefore);
        ExtractionRules.Holder.set(extractionBefore);
        LiquidCalibration.reset();
    }

    @Test
    void miscibilityThresholdComesFromMixingRuleAtBoundary() {
        double limit = FluidRules.get().mixing().polarityGap();
        double scale = ReservoirRules.Holder.get().solubility().polarityScale();
        assertTrue(limit > 0.0 && limit < 1.0, "mixing.polarity_gap must split [0,1]: " + limit);
        assertTrue(scale > 0.0, "solubility.polarity_scale must be positive: " + scale);
        double target = scale * atanh(limit);
        double low = target;
        while (normalized(low, scale) > limit) {
            low = Math.nextDown(low);
        }
        double high = target;
        while (normalized(high, scale) <= limit) {
            high = Math.nextUp(high);
        }
        assertTrue(normalized(low, scale) <= limit);
        assertTrue(normalized(high, scale) > limit);

        ElementTable table = thresholdTable(low, high);
        CompositionData zero = species("A2", new ElementCount(0, 2));
        CompositionData below = mixed("AB", 0, 1);
        CompositionData above = mixed("AC", 0, 2);
        assertEquals(0.0, Solubility.polarityOf(table, zero), 0.0);
        double gapBelow = Math.abs(Solubility.polarityOf(table, zero)
                - Solubility.polarityOf(table, below));
        double gapAbove = Math.abs(Solubility.polarityOf(table, zero)
                - Solubility.polarityOf(table, above));
        assertTrue(gapBelow <= limit, "below gap " + gapBelow + " exceeds limit " + limit);
        assertTrue(gapAbove > limit, "above gap " + gapAbove + " stays within limit " + limit);

        assertTrue(LiquidLayers.miscible(table, zero, below));
        assertTrue(Miscibility.miscible(table, zero, below));
        assertFalse(LiquidLayers.miscible(table, zero, above));
        assertFalse(Miscibility.miscible(table, zero, above));
        assertTrue(Miscibility.miscible(table, zero, zero));

        ContentCell zeroCell = ContentCell.of(zero, 1.0, 0.5);
        ContentCell belowCell = ContentCell.of(below, 1.0, 0.5);
        ContentCell aboveCell = ContentCell.of(above, 1.0, 0.5);
        assertTrue(Miscibility.miscible(table, zeroCell, belowCell));
        assertFalse(Miscibility.miscible(table, zeroCell, aboveCell));
        assertTrue(Miscibility.miscible(table, ContentCell.EMPTY, aboveCell));
        assertTrue(Miscibility.miscible(table, aboveCell, ContentCell.EMPTY));

        System.out.println("D18|miscibility|polarityGap=" + limit
                + "|gapBelow=" + gapBelow + "|belowMiscible=true"
                + "|gapAbove=" + gapAbove + "|aboveMiscible=false");
    }

    @Test
    void densityAndPolarityHaveSeparateRolesInMiscibilityAndLayerOrder() {
        double limit = FluidRules.get().mixing().polarityGap();
        double densityGap = FluidRules.get().mixing().densityGap();
        double scale = ReservoirRules.Holder.get().solubility().polarityScale();
        double high = scale * atanh(limit);
        while (normalized(high, scale) <= limit) {
            high = Math.nextUp(high);
        }

        ElementTable densityTable = new ElementTable(5151L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 1.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 0.0, 9.0, 6, 3.0,
                        List.of(), false)));
        CompositionData light = species("A2", new ElementCount(0, 2));
        CompositionData heavy = species("B2", new ElementCount(1, 2));
        assertEquals(0.0, Solubility.polarityOf(densityTable, light), 0.0);
        assertEquals(0.0, Solubility.polarityOf(densityTable, heavy), 0.0);
        ContentCell lightCell = ContentCell.of(light, 1.0, 0.5);
        ContentCell heavyCell = ContentCell.of(heavy, 1.0, 0.5);
        double densityDifference = Math.abs(Miscibility.density(densityTable, lightCell)
                - Miscibility.density(densityTable, heavyCell));
        assertTrue(densityDifference > densityGap,
                "fixture density gap " + densityDifference + " must exceed " + densityGap);
        assertTrue(LiquidLayers.miscible(densityTable, light, heavy));
        assertTrue(Miscibility.miscible(densityTable, light, heavy));
        assertTrue(Miscibility.miscible(densityTable, lightCell, heavyCell));
        ContentCell samePolarityCell = new ContentCell(1.0,
                orderedMap(light, 1.0, heavy, 1.0), 300.0);
        List<LiquidLayers.Layer> samePolarityLayers = LiquidLayers.of(densityTable,
                samePolarityCell);
        assertEquals(1, samePolarityLayers.size());
        assertEquals(1.0, samePolarityLayers.getFirst().amounts().get(light), TOLERANCE);
        assertEquals(1.0, samePolarityLayers.getFirst().amounts().get(heavy), TOLERANCE);

        ElementTable equalDensityTable = thresholdTable(0.0, high);
        CompositionData nonpolar = species("A2", new ElementCount(0, 2));
        CompositionData polar = mixed("AC", 0, 2);
        ContentCell nonpolarCell = ContentCell.of(nonpolar, 1.0, 0.5);
        ContentCell polarCell = ContentCell.of(polar, 1.0, 0.5);
        assertEquals(Miscibility.density(equalDensityTable, nonpolarCell),
                Miscibility.density(equalDensityTable, polarCell), 0.0);
        assertFalse(LiquidLayers.miscible(equalDensityTable, nonpolar, polar));
        assertFalse(Miscibility.miscible(equalDensityTable, nonpolarCell, polarCell));
        ContentCell polarCellMixture = new ContentCell(1.0,
                orderedMap(nonpolar, 1.0, polar, 1.0), 300.0);
        List<LiquidLayers.Layer> polarLayers = LiquidLayers.of(equalDensityTable,
                polarCellMixture);
        assertEquals(2, polarLayers.size());
        for (LiquidLayers.Layer layer : polarLayers) {
            assertTrue(layer.amounts().containsKey(nonpolar) ^ layer.amounts().containsKey(polar));
        }
        assertEquals(1.0, polarLayers.get(0).amounts().getOrDefault(nonpolar, 0.0)
                + polarLayers.get(1).amounts().getOrDefault(nonpolar, 0.0), TOLERANCE);
        assertEquals(1.0, polarLayers.get(0).amounts().getOrDefault(polar, 0.0)
                + polarLayers.get(1).amounts().getOrDefault(polar, 0.0), TOLERANCE);

        ElementTable orderedTable = new ElementTable(5152L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 1.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "C", "c", 3, high, 9.0, 6, 3.0,
                        List.of(), false)));
        CompositionData lowDensity = species("A2", new ElementCount(0, 2));
        CompositionData highDensity = mixed("AC", 0, 1);
        assertFalse(LiquidLayers.miscible(orderedTable, lowDensity, highDensity));
        ContentCell orderedCell = new ContentCell(1.0,
                orderedMap(lowDensity, 1.0, highDensity, 1.0), 300.0);
        List<LiquidLayers.Layer> orderedLayers = LiquidLayers.of(orderedTable, orderedCell);
        assertEquals(2, orderedLayers.size());
        assertTrue(orderedLayers.get(0).density() > orderedLayers.get(1).density());
        assertTrue(orderedLayers.get(0).amounts().containsKey(highDensity));
        assertTrue(orderedLayers.get(1).amounts().containsKey(lowDensity));

        System.out.println("D18|roles|polarityGap=" + limit + "|densityGap=" + densityGap
                + "|samePolarityDensityDifference=" + densityDifference
                + "|samePolarityLayers=" + samePolarityLayers.size()
                + "|sameDensityPolarityLayers=" + polarLayers.size()
                + "|densityOrdered=" + orderedLayers.get(0).amounts().keySet());
    }

    @Test
    void solubilityBoundaryFollowsReservoirRules() {
        ReservoirRules.Solubility rules = ReservoirRules.Holder.get().solubility();
        double limit = FluidRules.get().mixing().polarityGap();
        double scale = rules.polarityScale();
        double polarTarget = limit + (1.0 - limit) * 0.6;
        ElementTable table = new ElementTable(5153L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 0.0, 2.0, 6, 3.0,
                        List.of(), false),
                new Element(2, 1, 3, "C", "c", 4, scale * atanh(polarTarget), 2.0, 8, 3.0,
                        List.of(), false)));
        CompositionData solute = species("A2", new ElementCount(0, 2));
        CompositionData solvent = species("B2", new ElementCount(1, 2));
        CompositionData polar = mixed("AC", 0, 2);
        CompoundMetrics metrics = CompoundMetrics.of(table, solute.counts());
        double expected = rules.base() * Math.exp(-(rules.polarityWeight()
                * Math.abs(Solubility.polarityOf(rules, metrics))
                + rules.cohesionWeight() * Math.max(0.0, metrics.cohesion()))
                / (rules.gasConstant() * 300.0));
        assertEquals(expected, Solubility.of(table, solute, 300.0, 0.0), TOLERANCE);
        assertTrue(Solubility.of(table, polar, 300.0, 0.0)
                < Solubility.of(table, polar, 300.0, polarTarget));
        assertTrue(Solubility.of(table, solute, 400.0, 0.0)
                > Solubility.of(table, solute, 300.0, 0.0));
        assertEquals(0.0, Solubility.of(null, solute, 300.0, 0.0), 0.0);
        assertEquals(0.0, Solubility.of(table, null, 300.0, 0.0), 0.0);
        assertEquals(0.0, Solubility.of(table, CompositionData.EMPTY, 300.0, 0.0), 0.0);

        double saturation = Solubility.of(table, solute, 300.0, 0.0);
        assertTrue(saturation > 0.0 && saturation < 1.0,
                "saturation must lie inside the base scale: " + saturation);
        double solventAmount = 1.0;
        double boundary = solventAmount * saturation / (1.0 - saturation);
        Map<CompositionData, Double> probe = new LinkedHashMap<>();
        probe.put(solute, boundary);
        probe.put(solvent, solventAmount);
        assertEquals(1.0, Solubility.activityCoefficient(table, probe, solute, 300.0), TOLERANCE);
        Map<CompositionData, Double> below = new LinkedHashMap<>();
        below.put(solute, boundary * (1.0 - 1.0e-9));
        below.put(solvent, solventAmount);
        Map<CompositionData, Double> above = new LinkedHashMap<>();
        above.put(solute, boundary * (1.0 + 1.0e-9));
        above.put(solvent, solventAmount);
        assertTrue(Solubility.accepts(table, below, solute, 300.0));
        assertFalse(Solubility.accepts(table, above, solute, 300.0));
        assertFalse(Solubility.accepts(table, Map.of(solute, boundary), solute, 300.0));
        assertFalse(Solubility.accepts(table, Map.of(), solute, 300.0));

        System.out.println("D18|solubility|saturation=" + saturation
                + "|boundaryMoles=" + boundary + "|belowAccepted=true|aboveAccepted=false");
    }

    @Test
    void sameIdentityEntriesAndTransfersMergeWithoutLosingMoles() {
        ElementTable table = layerTable();
        CompositionData nonpolar = species("A2", new ElementCount(0, 2));
        CompositionData polar = mixed("AC", 0, 2);
        CompositionData solute = mixed("AB", 0, 1);
        List<ContentCell.Entry> forward = List.of(
                new ContentCell.Entry(nonpolar, 1.25),
                new ContentCell.Entry(solute, 0.25),
                new ContentCell.Entry(nonpolar, 0.75),
                new ContentCell.Entry(polar, 2.0),
                new ContentCell.Entry(nonpolar, 0.5));
        List<ContentCell.Entry> backward = new ArrayList<>(forward);
        Collections.reverse(backward);
        ContentCell first = ContentCell.fromEntries(0.6, forward, 300.0);
        ContentCell second = ContentCell.fromEntries(0.6, backward, 300.0);
        assertEquals(first, second);
        assertEquals(3, first.moles().size());
        assertEquals(2.5, first.moles().get(nonpolar), TOLERANCE);
        assertEquals(2.0, first.moles().get(polar), TOLERANCE);
        assertEquals(0.25, first.moles().get(solute), TOLERANCE);
        assertEquals(List.copyOf(first.moles().keySet()),
                List.copyOf(second.moles().keySet()));

        ContentCell added = first.add(nonpolar, 0.5, 0.2, LiquidVolume.FULL).cell();
        assertEquals(3, added.moles().size());
        assertEquals(3.0, added.moles().get(nonpolar), TOLERANCE);
        assertEquals(0.8, added.volume(), TOLERANCE);

        Map<CompositionData, Double> sourceMoles = new LinkedHashMap<>();
        sourceMoles.put(nonpolar, 1.0);
        sourceMoles.put(solute, 0.25);
        sourceMoles.put(polar, 0.5);
        Map<CompositionData, Double> targetMoles = new LinkedHashMap<>();
        targetMoles.put(nonpolar, 2.0);
        targetMoles.put(polar, 2.0);
        ContentCell source = new ContentCell(0.4, sourceMoles, 300.0);
        ContentCell target = new ContentCell(0.4, targetMoles, 300.0);
        LiquidTransfer plan = LiquidTransfer.plan(table, source, target, source.volume(),
                LiquidVolume.FULL);
        assertNotNull(plan);
        assertTrue(plan.source().empty());
        assertEquals(0.8, plan.target().volume(), TOLERANCE);
        assertEquals(3, plan.target().moles().size());
        assertEquals(3.0, plan.target().moles().get(nonpolar), TOLERANCE);
        assertEquals(2.5, plan.target().moles().get(polar), TOLERANCE);
        assertEquals(0.25, plan.target().moles().get(solute), TOLERANCE);

        ContentCell reversedSource = new ContentCell(0.4, reverse(sourceMoles), 300.0);
        ContentCell reversedTarget = new ContentCell(0.4, reverse(targetMoles), 300.0);
        LiquidTransfer reversedPlan = LiquidTransfer.plan(table, reversedSource,
                reversedTarget, reversedSource.volume(), LiquidVolume.FULL);
        assertNotNull(reversedPlan);
        assertEquals(plan.source(), reversedPlan.source());
        assertEquals(plan.target(), reversedPlan.target());
        assertEquals(List.copyOf(plan.target().moles().keySet()),
                List.copyOf(reversedPlan.target().moles().keySet()));

        Map<CompositionData, Double> before = totals(source, target);
        Map<CompositionData, Double> after = totals(plan.source(), plan.target());
        assertTotals(before, after, TOLERANCE, "transfer merge");
        for (CompositionData identity : union(before, after)) {
            System.out.println("D19|merge|identity=" + identity.canonicalKey()
                    + "|formula=" + identity.formula()
                    + "|before=" + before.get(identity)
                    + "|after=" + after.get(identity));
        }
    }

    @Test
    void phaseAndLayerViewsConserveEachIdentityAcrossMerge() {
        ElementTable table = layerTable();
        CompositionData nonpolar = species("A2", new ElementCount(0, 2));
        CompositionData polar = mixed("AC", 0, 2);
        CompositionData solute = mixed("AB", 0, 1);
        ContentCell source = new ContentCell(0.5,
                orderedMap(nonpolar, 2.0, solute, 0.25), 300.0);
        ContentCell target = new ContentCell(0.5,
                orderedMap(nonpolar, 2.0, polar, 4.0, solute, 0.25), 300.0);
        LiquidTransfer plan = LiquidTransfer.plan(table, source, target, source.volume(),
                LiquidVolume.FULL);
        assertNotNull(plan);
        assertTrue(plan.source().empty());
        ContentCell merged = plan.target();
        assertEquals(1.0, merged.volume(), TOLERANCE);
        assertEquals(4.0, merged.moles().get(nonpolar), TOLERANCE);
        assertEquals(4.0, merged.moles().get(polar), TOLERANCE);
        assertEquals(0.5, merged.moles().get(solute), TOLERANCE);
        Map<CompositionData, Double> before = totals(source, target);
        Map<CompositionData, Double> afterMerge = totals(plan.source(), merged);
        assertTotals(before, afterMerge, TOLERANCE, "phase input merge");

        assertFalse(LiquidLayers.miscible(table, nonpolar, polar));
        PhaseDistribution.Result result = PhaseDistribution.of(table, merged);
        assertEquals(2, result.phases().size());
        Map<CompositionData, Double> totals = result.totals();
        assertTotals(merged.moles(), totals, TOLERANCE, "phase totals");
        assertEquals(merged.totalMoles(), result.totalMoles(), TOLERANCE);
        assertEquals(merged.volume(), result.totalVolume(), TOLERANCE);
        assertTrue(result.phases().get(0).density() >= result.phases().get(1).density());
        assertTrue(result.phases().get(0).polarity() >= result.phases().get(1).polarity());
        int nonpolarPhases = 0;
        int polarPhases = 0;
        for (PhaseDistribution.Phase phase : result.phases()) {
            boolean hasNonpolar = phase.amounts().containsKey(nonpolar);
            boolean hasPolar = phase.amounts().containsKey(polar);
            assertFalse(hasNonpolar && hasPolar,
                    "immiscible media shared a phase: " + phase.amounts());
            if (hasNonpolar) {
                nonpolarPhases++;
                assertEquals(4.0, phase.amounts().get(nonpolar), TOLERANCE);
            }
            if (hasPolar) {
                polarPhases++;
                assertEquals(4.0, phase.amounts().get(polar), TOLERANCE);
            }
            double portion = phase.amounts().getOrDefault(solute, 0.0);
            assertTrue(portion > 0.0 && portion < 0.5,
                    "solute must partition across both phases: " + portion);
        }
        assertEquals(1, nonpolarPhases);
        assertEquals(1, polarPhases);

        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, merged);
        assertEquals(result.phases().size(), layers.size());
        Map<CompositionData, Double> layerTotals = new LinkedHashMap<>();
        double totalVolume = 0.0;
        double totalMoles = 0.0;
        for (int index = 0; index < layers.size(); index++) {
            PhaseDistribution.Phase phase = result.phases().get(index);
            LiquidLayers.Layer layer = layers.get(index);
            assertEquals(phase.amounts(), layer.amounts());
            assertEquals(List.copyOf(layer.amounts().keySet()), layer.species());
            assertEquals(phase.moles(), layer.moles(), 1.0e-12);
            assertEquals(phase.volume(), layer.volume(), 1.0e-12);
            assertEquals(phase.density(), layer.density(), 1.0e-12);
            totalVolume += layer.volume();
            totalMoles += layer.moles();
            layer.amounts().forEach((identity, amount) ->
                    layerTotals.merge(identity, amount, Double::sum));
            System.out.println("D19|phase|index=" + index
                    + "|density=" + layer.density()
                    + "|volume=" + layer.volume()
                    + "|amounts=" + describe(layer.amounts()));
        }
        assertEquals(merged.volume(), totalVolume, TOLERANCE);
        assertEquals(merged.totalMoles(), totalMoles, TOLERANCE);
        assertTotals(merged.moles(), layerTotals, TOLERANCE, "layer totals");
        for (CompositionData identity : union(before, afterMerge)) {
            System.out.println("D19|layers|identity=" + identity.canonicalKey()
                    + "|formula=" + identity.formula()
                    + "|before=" + before.get(identity)
                    + "|afterMerge=" + afterMerge.get(identity)
                    + "|afterLayers=" + layerTotals.get(identity));
        }

        assertEquals(phaseSignature(result), phaseSignature(PhaseDistribution.of(table, merged)));
        assertEquals(layerSignature(layers), layerSignature(LiquidLayers.of(table, merged)));
        ContentCell reversed = new ContentCell(merged.volume(), reverse(merged.moles()),
                merged.temperature());
        assertEquals(phaseSignature(result), phaseSignature(PhaseDistribution.of(table, reversed)));
        assertEquals(layerSignature(layers), layerSignature(LiquidLayers.of(table, reversed)));
    }

    @Test
    void sameFormulaDifferentStructureStaysDistinctInLayers() {
        ElementTable table = layerTable();
        ElementCount count = new ElementCount(0, 2);
        CompositionData first = new CompositionData("A2",
                new SpeciesIdentity(List.of(count), Optional.of(11L)));
        CompositionData second = new CompositionData("A2",
                new SpeciesIdentity(List.of(count), Optional.of(22L)));
        assertNotEquals(first, second);
        assertEquals(first.formula(), second.formula());
        assertEquals(first.counts(), second.counts());
        ContentCell cell = ContentCell.fromEntries(0.8, List.of(
                new ContentCell.Entry(first, 1.25),
                new ContentCell.Entry(second, 2.75),
                new ContentCell.Entry(first, 0.5)), 300.0);
        assertEquals(2, cell.moles().size());
        assertEquals(1.75, cell.moles().get(first), TOLERANCE);
        assertEquals(2.75, cell.moles().get(second), TOLERANCE);
        PhaseDistribution.Result result = PhaseDistribution.of(table, cell);
        assertEquals(1, result.phases().size());
        assertEquals(1.75, result.totals().get(first), TOLERANCE);
        assertEquals(2.75, result.totals().get(second), TOLERANCE);
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertEquals(1, layers.size());
        assertEquals(Set.of(first, second), layers.getFirst().amounts().keySet());
        assertEquals(1.75, layers.getFirst().amounts().get(first), TOLERANCE);
        assertEquals(2.75, layers.getFirst().amounts().get(second), TOLERANCE);
        System.out.println("D19|structure|first=" + first.canonicalKey()
                + "|second=" + second.canonicalKey()
                + "|layers=" + layers.size()
                + "|amounts=" + describe(layers.getFirst().amounts()));
    }

    @Test
    void emptyCellsYieldNoLayersAndDoNotSeparate() {
        ElementTable table = layerTable();
        assertTrue(LiquidLayers.of(table, ContentCell.EMPTY).isEmpty());
        assertTrue(LiquidLayers.of(table, null).isEmpty());
        assertTrue(PhaseDistribution.of(table, ContentCell.EMPTY).phases().isEmpty());
        assertTrue(PhaseDistribution.of(table, null).phases().isEmpty());
        ContentCell polar = ContentCell.of(mixed("AC", 0, 2), 1.0, 0.5);
        assertTrue(Miscibility.miscible(table, ContentCell.EMPTY, polar));
        assertTrue(Miscibility.miscible(table, polar, ContentCell.EMPTY));
        assertTrue(Miscibility.miscible(table, ContentCell.EMPTY, ContentCell.EMPTY));
    }

    private static ElementTable layerTable() {
        double limit = FluidRules.get().mixing().polarityGap();
        double scale = ReservoirRules.Holder.get().solubility().polarityScale();
        double medium = limit + (1.0 - limit) * 0.6;
        double solute = limit * 0.8;
        return new ElementTable(4242L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, scale * atanh(solute), 2.0, 6, 3.0,
                        List.of(), false),
                new Element(2, 1, 3, "C", "c", 4, scale * atanh(medium), 4.0, 8, 3.0,
                        List.of(), false)));
    }

    private static ElementTable thresholdTable(double lowAffinity, double highAffinity) {
        return new ElementTable(5150L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 3.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, lowAffinity, 3.0, 6, 3.0,
                        List.of(), false),
                new Element(2, 1, 3, "C", "c", 4, highAffinity, 3.0, 8, 3.0,
                        List.of(), false)));
    }

    private static CompositionData species(String formula, ElementCount... counts) {
        return new CompositionData(formula, List.of(counts));
    }

    private static CompositionData mixed(String formula, int first, int second) {
        return new CompositionData(formula, List.of(
                new ElementCount(first, 1), new ElementCount(second, 1)));
    }

    private static double atanh(double value) {
        return 0.5 * Math.log((1.0 + value) / (1.0 - value));
    }

    private static double normalized(double affinity, double scale) {
        return Math.tanh(affinity / Math.max(1.0e-9, scale));
    }

    private static Map<CompositionData, Double> orderedMap(CompositionData first,
                                                           double firstAmount,
                                                           CompositionData second,
                                                           double secondAmount) {
        Map<CompositionData, Double> map = new LinkedHashMap<>();
        map.put(first, firstAmount);
        map.put(second, secondAmount);
        return map;
    }

    private static Map<CompositionData, Double> orderedMap(CompositionData first,
                                                           double firstAmount,
                                                           CompositionData second,
                                                           double secondAmount,
                                                           CompositionData third,
                                                           double thirdAmount) {
        Map<CompositionData, Double> map = new LinkedHashMap<>();
        map.put(first, firstAmount);
        map.put(second, secondAmount);
        map.put(third, thirdAmount);
        return map;
    }

    private static Map<CompositionData, Double> reverse(Map<CompositionData, Double> source) {
        List<Map.Entry<CompositionData, Double>> entries = new ArrayList<>(source.entrySet());
        Collections.reverse(entries);
        Map<CompositionData, Double> result = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : entries) {
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private static Map<CompositionData, Double> totals(ContentCell... cells) {
        Map<CompositionData, Double> totals = new LinkedHashMap<>();
        for (ContentCell cell : cells) {
            cell.moles().forEach((identity, amount) ->
                    totals.merge(identity, amount, Double::sum));
        }
        return totals;
    }

    private static List<CompositionData> union(Map<CompositionData, Double> first,
                                               Map<CompositionData, Double> second) {
        Set<CompositionData> union = new LinkedHashSet<>();
        union.addAll(first.keySet());
        union.addAll(second.keySet());
        List<CompositionData> ordered = new ArrayList<>(union);
        ordered.sort(Comparator.comparing(CompositionData::canonicalKey));
        return ordered;
    }

    private static void assertTotals(Map<CompositionData, Double> before,
                                     Map<CompositionData, Double> after,
                                     double tolerance, String label) {
        for (CompositionData identity : union(before, after)) {
            double expected = before.getOrDefault(identity, 0.0);
            double actual = after.getOrDefault(identity, 0.0);
            assertEquals(expected, actual, tolerance * Math.max(1.0, Math.abs(expected)),
                    label + " " + identity.canonicalKey());
        }
    }

    private static String phaseSignature(PhaseDistribution.Result result) {
        StringBuilder text = new StringBuilder();
        for (PhaseDistribution.Phase phase : result.phases()) {
            text.append(phase.signature()).append('|').append(phase.polarity())
                    .append('|').append(phase.volume()).append('|').append(phase.density())
                    .append(';');
        }
        return text.toString();
    }

    private static String layerSignature(List<LiquidLayers.Layer> layers) {
        StringBuilder text = new StringBuilder();
        for (LiquidLayers.Layer layer : layers) {
            text.append(layer.species().stream().map(CompositionData::canonicalKey)
                    .reduce((first, second) -> first + "," + second).orElse(""))
                    .append('|').append(layer.moles())
                    .append('|').append(layer.volume())
                    .append('|').append(layer.density())
                    .append(';');
        }
        return text.toString();
    }

    private static String describe(Map<CompositionData, Double> amounts) {
        Map<String, String> ordered = new TreeMap<>();
        amounts.forEach((identity, amount) ->
                ordered.put(identity.canonicalKey(), identity.formula() + "=" + amount));
        return ordered.toString();
    }
}
