package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LiquidTransferFixtureTest {
    private static final CompositionData A = new CompositionData("A", List.of(new ElementCount(0, 1)));

    private static CompositionData structured(String formula, long hash) {
        return new CompositionData(formula, new SpeciesIdentity(List.of(new ElementCount(0, 1)),
                Optional.of(hash)));
    }

    private static CompositionData variant(int id) {
        return new CompositionData("X" + id, List.of(new ElementCount(0, id, 2)));
    }

    private static ContentCell cell(double volume, double temperature,
                                    CompositionData species, double amount) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(species, amount);
        return new ContentCell(volume, moles, temperature);
    }

    private static ContentCell cell(double volume, double temperature,
                                    CompositionData first, double firstAmount,
                                    CompositionData second, double secondAmount) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(first, firstAmount);
        moles.put(second, secondAmount);
        return new ContentCell(volume, moles, temperature);
    }

    private static ContentCell snapshot(ContentCell cell) {
        return new ContentCell(cell.volume(), new LinkedHashMap<>(cell.moles()), cell.temperature());
    }

    private static String describe(ContentCell cell) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            parts.add(entry.getKey().formula() + "/" + entry.getKey().canonicalKey() + "=" + entry.getValue());
        }
        return "V=" + cell.volume() + " T=" + cell.temperature() + " [" + String.join(", ", parts) + "]";
    }

    private static void evidence(String fixture, String label, ContentCell sourceBefore,
                                 ContentCell targetBefore, LiquidTransfer result) {
        System.out.println(fixture + " | " + label + " | srcBefore=" + describe(sourceBefore)
                + " | tgtBefore=" + describe(targetBefore) + " | committed=" + (result != null)
                + (result == null ? "" : " | srcAfter=" + describe(result.source())
                + " | tgtAfter=" + describe(result.target())));
    }

    private static void assertRejected(String fixture, String label, ContentCell source,
                                       ContentCell target, double requested, double capacity) {
        ContentCell sourceBefore = snapshot(source);
        ContentCell targetBefore = snapshot(target);
        LiquidTransfer result = LiquidTransfer.plan(null, source, target, requested, capacity);
        evidence(fixture, label, sourceBefore, targetBefore, result);
        assertNull(result, label);
        assertEquals(sourceBefore, source, label + " source mutated");
        assertEquals(targetBefore, target, label + " target mutated");
    }

    private static double tolerance(double first, double second) {
        return 1e-15 + 1e-9 * Math.max(Math.abs(first), Math.abs(second));
    }

    private static void assertClosed(String fixture, String label, ContentCell sourceBefore,
                                     ContentCell targetBefore, LiquidTransfer result) {
        evidence(fixture, label, sourceBefore, targetBefore, result);
        assertNotNull(result, label);
        Set<CompositionData> species = new LinkedHashSet<>();
        species.addAll(sourceBefore.moles().keySet());
        species.addAll(targetBefore.moles().keySet());
        species.addAll(result.source().moles().keySet());
        species.addAll(result.target().moles().keySet());
        for (CompositionData entry : species) {
            double out = sourceBefore.moles().getOrDefault(entry, 0.0)
                    - result.source().moles().getOrDefault(entry, 0.0);
            double in = result.target().moles().getOrDefault(entry, 0.0)
                    - targetBefore.moles().getOrDefault(entry, 0.0);
            assertEquals(out, in, tolerance(out, in), label + " mol closure " + entry.formula());
            assertTrue(out >= 0.0, label + " source gained " + entry.formula());
        }
        double outVolume = sourceBefore.volume() - result.source().volume();
        double inVolume = result.target().volume() - targetBefore.volume();
        assertEquals(outVolume, inVolume, tolerance(outVolume, inVolume), label + " volume closure");
        assertEquals(sourceBefore.temperature(), result.source().temperature(), label + " source temperature");
    }

    @Test
    void sameCompositionDifferentStructureMovesEachSpeciesSeparately() {
        var s11 = structured("X2", 11);
        var s22 = structured("X2", 22);
        assertNotEquals(s11, s22);
        assertEquals(s11.counts(), s22.counts());
        var source = cell(1.0, 300.0, s11, 2.0, s22, 1.0);
        var target = cell(0.25, 310.0, s11, 0.5);
        var result = LiquidTransfer.plan(null, source, target, 1.0, 0.75);
        assertClosed("STRUCT", "hash11+hash22", source, target, result);
        assertEquals(2, result.target().moles().size());
        assertEquals(1.5, result.target().moles().get(s11));
        assertEquals(0.5, result.target().moles().get(s22));
        assertEquals(1.0, result.source().moles().get(s11));
        assertEquals(0.5, result.source().moles().get(s22));
    }

    @Test
    void sameCompositionDifferentStructureDoesNotMergeOnCredit() {
        var s11 = structured("X2", 11);
        var s22 = structured("X2", 22);
        var source = cell(1.0, 300.0, s22, 2.0);
        var target = cell(0.25, 310.0, s11, 0.5);
        var result = LiquidTransfer.plan(null, source, target, 1.0, 0.75);
        assertClosed("STRUCT", "hash11 target receives hash22", source, target, result);
        assertEquals(2, result.target().moles().size());
        assertEquals(0.5, result.target().moles().get(s11));
        assertEquals(1.0, result.target().moles().get(s22));
    }

    @Test
    void differentVariantsMoveSeparatelyAndKeepVariantKeys() {
        var main = variant(0);
        var other = variant(7);
        assertNotEquals(main, other);
        var source = cell(1.0, 300.0, main, 3.0, other, 0.75);
        var target = cell(0.375, 310.0, other, 0.5);
        var result = LiquidTransfer.plan(null, source, target, 1.0, 0.75);
        assertClosed("VARIANT", "variant0+variant7", source, target, result);
        assertEquals(2, result.target().moles().size());
        assertEquals(1.125, result.target().moles().get(main));
        assertEquals(0.78125, result.target().moles().get(other));
        Set<Integer> variants = new LinkedHashSet<>();
        for (var key : result.target().atomMoles().keySet()) {
            variants.add(key.variantId());
        }
        assertTrue(variants.contains(0));
        assertTrue(variants.contains(7));
    }

    @Test
    void differentVariantReceivesWithoutOverwritingMainVariant() {
        var main = variant(0);
        var other = variant(7);
        var source = cell(1.0, 300.0, other, 2.0);
        var target = cell(0.25, 310.0, main, 0.5);
        var result = LiquidTransfer.plan(null, source, target, 1.0, 0.75);
        assertClosed("VARIANT", "variant0 target receives variant7", source, target, result);
        assertEquals(2, result.target().moles().size());
        assertEquals(0.5, result.target().moles().get(main));
        assertEquals(1.0, result.target().moles().get(other));
    }

    @Test
    void traceMoleTransfersWhenStillRepresentable() {
        var source = cell(1.0, 300.0, A, 2.0, TRACE, 1e-6);
        var target = new ContentCell(0.0, Map.of(), 310.0);
        var result = LiquidTransfer.plan(null, source, target, 1.0, 0.5);
        assertClosed("TRACE", "1e-6 representable", source, target, result);
        assertEquals(5e-7, result.target().moles().get(TRACE), 1e-15);
        assertTrue(result.target().moles().containsKey(TRACE));
    }

    @Test
    void subnormalSpeciesPortionRejectsWholeBatch() {
        var source = new ContentCell(1.0, new LinkedHashMap<>(Map.of(
                A, 1.0, TRACE, 1e-6, SUBNORMAL, Double.MIN_VALUE)), 300.0);
        var target = cell(0.1, 310.0, A, 0.1);
        assertRejected("TRACE", "subnormal species portion underflows", source, target, 1.0, 0.5);
    }

    @Test
    void subnormalRequestRejectsWholeBatch() {
        var source = cell(1.0, 300.0, A, 2.0);
        var target = cell(0.5, 310.0, A, 0.5);
        assertRejected("TRACE", "subnormal requested volume", source, target, Double.MIN_VALUE, 1.0);
    }

    @Test
    void hugeTargetInventoryRejectsWholeBatch() {
        var source = cell(1.0, 300.0, A, 2.0, B, 1e-12);
        var target = cell(0.5, 310.0, A, 1e30);
        assertRejected("HUGE", "1e30 target credit unrepresentable", source, target, 1.0, 1.0);
    }

    @Test
    void hugeTargetInventoryRejectsOtherStructureToo() {
        var s22 = structured("X2", 22);
        var source = cell(1.0, 300.0, s22, 2.0);
        var target = cell(0.5, 310.0, s22, 1e30);
        assertRejected("HUGE", "1e30 target of same structure", source, target, 1.0, 1.0);
    }

    @Test
    void hugeUnrelatedInventoryDoesNotBlockTransfer() {
        var source = cell(1.0, 300.0, B, 2.0);
        var target = cell(0.5, 310.0, A, 1e30);
        var result = LiquidTransfer.plan(null, source, target, 1.0, 1.0);
        assertClosed("HUGE", "1e30 unrelated target species", source, target, result);
        assertEquals(1.0, result.target().moles().get(B));
        assertEquals(1e30, result.target().moles().get(A));
    }

    @Test
    void transferIsIndependentOfSpeciesInsertionOrder() {
        var s11 = structured("X2", 11);
        var s22 = structured("X2", 22);
        var firstSource = new ContentCell(1.0, molesOf(s11, 2.0, s22, 1.0), 300.0);
        var secondSource = new ContentCell(1.0, molesOf(s22, 1.0, s11, 2.0), 300.0);
        var firstTarget = new ContentCell(0.25, molesOf(s11, 0.5), 310.0);
        var secondTarget = new ContentCell(0.25, molesOf(s11, 0.5), 310.0);
        var first = LiquidTransfer.plan(null, firstSource, firstTarget, 1.0, 0.75);
        var second = LiquidTransfer.plan(null, secondSource, secondTarget, 1.0, 0.75);
        assertNotNull(first);
        assertNotNull(second);
        assertEquals(first.source(), second.source());
        assertEquals(first.target(), second.target());
        System.out.println("ORDER | reversed insertion | srcBefore=" + describe(firstSource)
                + " | tgtBefore=" + describe(firstTarget) + " | committed=true"
                + " | srcAfter=" + describe(first.source()) + " | tgtAfter=" + describe(first.target()));
        assertEquals(first, LiquidTransfer.plan(null, firstSource, firstTarget, 1.0, 0.75));
    }

    private static final CompositionData TRACE = new CompositionData("T", List.of(new ElementCount(1, 1)));
    private static final CompositionData SUBNORMAL = new CompositionData("S", List.of(new ElementCount(2, 1)));
    private static final CompositionData B = new CompositionData("B", List.of(new ElementCount(3, 1)));

    private static Map<CompositionData, Double> molesOf(CompositionData first, double firstAmount) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(first, firstAmount);
        return moles;
    }

    private static Map<CompositionData, Double> molesOf(CompositionData first, double firstAmount,
                                                        CompositionData second, double secondAmount) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(first, firstAmount);
        moles.put(second, secondAmount);
        return moles;
    }
}
