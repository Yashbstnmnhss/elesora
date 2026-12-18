package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.InventoryTransfer;
import com.agsl.elesora.materialize.liquid.PortionMath;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbFloatBoundaryTest {
    private static final double EXACT_TINY = 1.0 - Math.nextDown(1.0);
    private static final double NON_REPRESENTABLE_TINY = 1.0e-16;
    private static final SpeciesIdentity LIGHT = new SpeciesIdentity(
            List.of(new ElementCount(0, 0, 2)), Optional.of(11L));
    private static final SpeciesIdentity HEAVY = new SpeciesIdentity(
            List.of(new ElementCount(0, 1, 2)), Optional.of(22L));
    private static final CompositionData FIRST = new CompositionData("A",
            List.of(new ElementCount(0, 1)));
    private static final CompositionData TRACE = new CompositionData("T",
            List.of(new ElementCount(1, 1)));

    private static double documentedTolerance(double first, double second) {
        return 1.0e-12 + 1.0e-9 * Math.max(Math.abs(first), Math.abs(second));
    }

    private static void assertSafe(Map<SpeciesIdentity, Double> values, String label) {
        for (Map.Entry<SpeciesIdentity, Double> entry : values.entrySet()) {
            assertNotNull(entry.getKey(), label + " key");
            assertNotNull(entry.getValue(), label + " value");
            assertTrue(Double.isFinite(entry.getValue()), label + " finite " + entry.getValue());
            assertTrue(entry.getValue() >= 0.0, label + " nonnegative " + entry.getValue());
        }
    }

    private static void assertClosed(Map<SpeciesIdentity, Double> sourceBefore,
                                     Map<SpeciesIdentity, Double> targetBefore,
                                     InventoryTransfer.Plan plan, String label) {
        assertSafe(plan.source(), label + " source");
        assertSafe(plan.target(), label + " target");
        assertSafe(plan.moved(), label + " moved");
        TreeSet<SpeciesIdentity> keys = new TreeSet<>(Comparator.comparing(SpeciesIdentity::key));
        keys.addAll(sourceBefore.keySet());
        keys.addAll(targetBefore.keySet());
        keys.addAll(plan.source().keySet());
        keys.addAll(plan.target().keySet());
        keys.addAll(plan.moved().keySet());
        for (SpeciesIdentity key : keys) {
            double out = sourceBefore.getOrDefault(key, 0.0)
                    - plan.source().getOrDefault(key, 0.0);
            double in = plan.target().getOrDefault(key, 0.0)
                    - targetBefore.getOrDefault(key, 0.0);
            double moved = plan.moved().getOrDefault(key, 0.0);
            assertTrue(out >= 0.0, label + " source gained " + key.key());
            assertTrue(in >= 0.0, label + " target lost " + key.key());
            assertTrue(moved >= 0.0, label + " negative moved " + key.key());
            assertEquals(moved, out, documentedTolerance(moved, out), label + " source closure");
            assertEquals(moved, in, documentedTolerance(moved, in), label + " target closure");
        }
    }

    private static void printPlan(String label, Map<SpeciesIdentity, Double> source,
                                  Map<SpeciesIdentity, Double> target,
                                  Map<SpeciesIdentity, Double> requested,
                                  Optional<InventoryTransfer.Plan> plan) {
        System.out.println("H1WbFloatBoundary | " + label
                + " | source=" + source + " | target=" + target + " | requested=" + requested
                + " | accepted=" + plan.isPresent()
                + (plan.map(value -> " | sourceAfter=" + value.source()
                + " | targetAfter=" + value.target() + " | moved=" + value.moved())
                .orElse("")));
    }

    @Test
    void portionMathZeroTinyAndUnderflowBoundaries() {
        assertEquals(0.0, PortionMath.portion(0.0, 1.0, 1.0));
        assertEquals(0.0, PortionMath.portion(1.0, 0.0, 1.0));
        assertEquals(0.0, PortionMath.portion(1.0, 1.0, 0.0));
        assertEquals(EXACT_TINY, PortionMath.portion(1.0, EXACT_TINY, 1.0));
        assertEquals(Double.MIN_VALUE, PortionMath.portion(Double.MIN_VALUE, 1.0, 1.0));
        assertEquals(EXACT_TINY, PortionMath.ratio(EXACT_TINY, 1.0));
        assertEquals(1.0, PortionMath.ratio(Double.MIN_VALUE, Double.MIN_VALUE));
        assertEquals(0.0, PortionMath.ratio(0.0, 1.0));

        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(FIRST, 1.0);
        moles.put(TRACE, Double.MIN_VALUE);
        Map<CompositionData, Double> portion = PortionMath.portionMoles(moles, EXACT_TINY);
        Map<CompositionData, Double> residual = PortionMath.residualMoles(moles, portion);
        assertEquals(Map.of(FIRST, EXACT_TINY), portion);
        assertFalse(portion.containsKey(TRACE));
        assertEquals(Math.nextDown(1.0), residual.get(FIRST));
        assertEquals(Double.MIN_VALUE, residual.get(TRACE));
        for (double value : portion.values()) {
            assertTrue(Double.isFinite(value) && value > 0.0);
        }
        for (double value : residual.values()) {
            assertTrue(Double.isFinite(value) && value > 0.0);
        }
        Map<CompositionData, Double> zeroPortion = PortionMath.portionMoles(moles, 0.0);
        assertTrue(zeroPortion.isEmpty());
        assertEquals(moles, PortionMath.residualMoles(moles, zeroPortion));
        System.out.println("H1WbFloatBoundary | portionMath | moles=" + moles
                + " | ratio=" + EXACT_TINY + " | portion=" + portion + " | residual=" + residual
                + " | zeroPortion=" + zeroPortion);
    }

    @Test
    void inventoryTransferZeroBoundaries() {
        Map<SpeciesIdentity, Double> source = Map.of(LIGHT, 1.0);
        for (double zero : new double[]{0.0, -0.0}) {
            Map<SpeciesIdentity, Double> requested = Map.of(LIGHT, zero);
            var plan = InventoryTransfer.plan(source, Map.of(), requested);
            printPlan("zero-request", source, Map.of(), requested, plan);
            assertTrue(plan.isEmpty());
        }
        var zeroSource = InventoryTransfer.plan(Map.of(LIGHT, 0.0), Map.of(),
                Map.of(LIGHT, EXACT_TINY));
        printPlan("zero-source", Map.of(LIGHT, 0.0), Map.of(), Map.of(LIGHT, EXACT_TINY), zeroSource);
        assertTrue(zeroSource.isEmpty());

        var zeroTarget = InventoryTransfer.plan(source, Map.of(LIGHT, 0.0),
                Map.of(LIGHT, EXACT_TINY)).orElseThrow();
        printPlan("zero-target-entry", source, Map.of(LIGHT, 0.0), Map.of(LIGHT, EXACT_TINY),
                Optional.of(zeroTarget));
        assertEquals(Math.nextDown(1.0), zeroTarget.source().get(LIGHT));
        assertEquals(EXACT_TINY, zeroTarget.target().get(LIGHT));
        assertClosed(source, Map.of(LIGHT, 0.0), zeroTarget, "zero-target-entry");

        var subnormalSource = InventoryTransfer.plan(Map.of(LIGHT, Double.MIN_VALUE),
                Map.of(), Map.of(LIGHT, Double.MIN_VALUE)).orElseThrow();
        printPlan("subnormal-source-only", Map.of(LIGHT, Double.MIN_VALUE), Map.of(),
                Map.of(LIGHT, Double.MIN_VALUE), Optional.of(subnormalSource));
        assertFalse(subnormalSource.source().containsKey(LIGHT));
        assertEquals(Double.MIN_VALUE, subnormalSource.target().get(LIGHT));
        assertEquals(Double.MIN_VALUE, subnormalSource.moved().get(LIGHT));
        assertTrue(InventoryTransfer.plan(subnormalSource.source(), subnormalSource.target(),
                Map.of(LIGHT, Double.MIN_VALUE)).isEmpty());
    }

    @Test
    void inventoryTransferTinyRepresentableAndUnrepresentableDifferences() {
        Map<SpeciesIdentity, Double> source = Map.of(LIGHT, 1.0);
        var exact = InventoryTransfer.plan(source, Map.of(),
                Map.of(LIGHT, EXACT_TINY)).orElseThrow();
        printPlan("exact-tiny", source, Map.of(), Map.of(LIGHT, EXACT_TINY), Optional.of(exact));
        assertEquals(Math.nextDown(1.0), exact.source().get(LIGHT));
        assertEquals(EXACT_TINY, exact.target().get(LIGHT));
        assertEquals(EXACT_TINY, exact.moved().get(LIGHT));
        assertClosed(source, Map.of(), exact, "exact-tiny");

        var unrepresentable = InventoryTransfer.plan(source, Map.of(),
                Map.of(LIGHT, NON_REPRESENTABLE_TINY));
        printPlan("nonrepresentable-tiny", source, Map.of(),
                Map.of(LIGHT, NON_REPRESENTABLE_TINY), unrepresentable);
        assertTrue(unrepresentable.isEmpty());

        var creditCollision = InventoryTransfer.plan(source, Map.of(LIGHT, 1.0),
                Map.of(LIGHT, EXACT_TINY));
        printPlan("target-credit-collision", source, Map.of(LIGHT, 1.0),
                Map.of(LIGHT, EXACT_TINY), creditCollision);
        assertTrue(creditCollision.isEmpty());

        var ordinaryTiny = InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(),
                Map.of(LIGHT, 1.0e-6)).orElseThrow();
        printPlan("tiny-1e-6", Map.of(LIGHT, 1.0), Map.of(), Map.of(LIGHT, 1.0e-6),
                Optional.of(ordinaryTiny));
        assertClosed(Map.of(LIGHT, 1.0), Map.of(), ordinaryTiny, "tiny-1e-6");
    }

    @Test
    void inventoryTransferRejectsInvalidOverdrawOverflowAndPartialCredit() {
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, Double.NaN), Map.of(),
                Map.of(LIGHT, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, Double.POSITIVE_INFINITY), Map.of(),
                Map.of(LIGHT, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, -1.0), Map.of(),
                Map.of(LIGHT, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(LIGHT, Double.NaN),
                Map.of(LIGHT, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(LIGHT, -1.0),
                Map.of(LIGHT, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(),
                Map.of(LIGHT, Double.NaN)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(),
                Map.of(LIGHT, Double.POSITIVE_INFINITY)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(),
                Map.of(LIGHT, -1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(),
                Map.of(LIGHT, Math.nextUp(1.0))).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0e308), Map.of(LIGHT, 1.0e308),
                Map.of(LIGHT, 1.0e308)).isEmpty());

        Map<SpeciesIdentity, Double> source = new LinkedHashMap<>();
        source.put(LIGHT, 1.0);
        source.put(HEAVY, 1.0);
        Map<SpeciesIdentity, Double> target = new LinkedHashMap<>();
        Map<SpeciesIdentity, Double> requested = new LinkedHashMap<>();
        requested.put(LIGHT, EXACT_TINY);
        requested.put(HEAVY, 2.0);
        var partial = InventoryTransfer.plan(source, target, requested);
        printPlan("whole-batch-reject", source, target, requested, partial);
        assertTrue(partial.isEmpty());
        assertEquals(1.0, source.get(LIGHT));
        assertEquals(1.0, source.get(HEAVY));
        assertTrue(target.isEmpty());

        Map<SpeciesIdentity, Double> unrelatedTarget = Map.of(HEAVY, 2.0);
        var preserved = InventoryTransfer.plan(source, unrelatedTarget,
                Map.of(LIGHT, EXACT_TINY)).orElseThrow();
        printPlan("unrelated-target-preserved", source, unrelatedTarget,
                Map.of(LIGHT, EXACT_TINY), Optional.of(preserved));
        assertEquals(2.0, preserved.target().get(HEAVY));
        assertEquals(0.0, preserved.moved().getOrDefault(HEAVY, 0.0));
        assertClosed(source, unrelatedTarget, preserved, "unrelated-target-preserved");
    }

    @Test
    void inventoryTransferRepeatedTinyStepsStayExactAndRejectAfterDepletion() {
        Map<SpeciesIdentity, Double> source = Map.of(LIGHT, 1.0);
        Map<SpeciesIdentity, Double> target = Map.of();
        double cumulativeMoved = 0.0;
        for (int step = 1; step <= 8; step++) {
            var plan = InventoryTransfer.plan(source, target,
                    Map.of(LIGHT, EXACT_TINY)).orElseThrow();
            double sourceError = Math.abs((source.get(LIGHT)
                    - plan.source().getOrDefault(LIGHT, 0.0)) - EXACT_TINY);
            double targetError = Math.abs((plan.target().getOrDefault(LIGHT, 0.0)
                    - target.getOrDefault(LIGHT, 0.0)) - EXACT_TINY);
            System.out.println("H1WbFloatBoundary | repeat-tiny-" + step
                    + " | sourceBefore=" + source.get(LIGHT)
                    + " | sourceAfter=" + plan.source().get(LIGHT)
                    + " | targetAfter=" + plan.target().get(LIGHT)
                    + " | sourceError=" + sourceError + " | targetError=" + targetError);
            assertClosed(source, target, plan, "repeat-tiny-" + step);
            source = plan.source();
            target = plan.target();
            cumulativeMoved += EXACT_TINY;
            assertEquals(0.0, sourceError);
            assertEquals(0.0, targetError);
            assertEquals(cumulativeMoved, target.get(LIGHT));
            assertEquals(1.0 - cumulativeMoved, source.get(LIGHT));
        }
        System.out.println("H1WbFloatBoundary | repeat-tiny-final | source=" + source
                + " | target=" + target + " | cumulativeMoved=" + cumulativeMoved);

        Map<SpeciesIdentity, Double> smallSource = Map.of(LIGHT, 2.0 * EXACT_TINY);
        Map<SpeciesIdentity, Double> smallTarget = Map.of();
        var first = InventoryTransfer.plan(smallSource, smallTarget,
                Map.of(LIGHT, EXACT_TINY)).orElseThrow();
        var second = InventoryTransfer.plan(first.source(), first.target(),
                Map.of(LIGHT, EXACT_TINY)).orElseThrow();
        var third = InventoryTransfer.plan(second.source(), second.target(),
                Map.of(LIGHT, EXACT_TINY));
        printPlan("depletion-step-1", smallSource, smallTarget, Map.of(LIGHT, EXACT_TINY),
                Optional.of(first));
        printPlan("depletion-step-2", first.source(), first.target(), Map.of(LIGHT, EXACT_TINY),
                Optional.of(second));
        printPlan("depletion-step-3", second.source(), second.target(), Map.of(LIGHT, EXACT_TINY),
                third);
        assertFalse(second.source().containsKey(LIGHT));
        assertEquals(2.0 * EXACT_TINY, second.target().get(LIGHT));
        assertTrue(third.isEmpty());
    }
}
