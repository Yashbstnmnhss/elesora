package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbFloatBoundaryTest {
    private static final double EXACT_TINY = 1.0 - Math.nextDown(1.0);
    private static final double NON_REPRESENTABLE_TINY = 1.0e-16;
    private static final CompositionData A = new CompositionData("A",
            List.of(new ElementCount(0, 1)));
    private static final CompositionData B = new CompositionData("B",
            List.of(new ElementCount(1, 1)));

    private static ContentCell cell(double volume, double temperature,
                                    CompositionData species, double amount) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(species, amount);
        return new ContentCell(volume, moles, temperature);
    }

    private static ContentCell empty(double temperature) {
        return new ContentCell(0.0, Map.of(), temperature);
    }

    private static double fixtureTolerance(double first, double second) {
        return 1.0e-15 + 1.0e-9 * Math.max(Math.abs(first), Math.abs(second));
    }

    private static void assertFiniteNonNegative(ContentCell cell, String label) {
        assertTrue(Double.isFinite(cell.volume()), label + " volume finite");
        assertTrue(cell.volume() >= 0.0, label + " volume nonnegative");
        assertTrue(Double.isFinite(cell.temperature()), label + " temperature finite");
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            assertNotNull(entry.getKey(), label + " species");
            assertNotNull(entry.getValue(), label + " moles");
            assertTrue(Double.isFinite(entry.getValue()), label + " moles finite");
            assertTrue(entry.getValue() > 0.0, label + " moles positive");
        }
    }

    private static void assertClosed(String label, ContentCell sourceBefore,
                                     ContentCell targetBefore, LiquidTransfer result) {
        assertFiniteNonNegative(sourceBefore, label + " sourceBefore");
        assertFiniteNonNegative(targetBefore, label + " targetBefore");
        assertFiniteNonNegative(result.source(), label + " sourceAfter");
        assertFiniteNonNegative(result.target(), label + " targetAfter");
        TreeSet<CompositionData> species = new TreeSet<>(
                Comparator.comparing(CompositionData::displayOrderKey));
        species.addAll(sourceBefore.moles().keySet());
        species.addAll(targetBefore.moles().keySet());
        species.addAll(result.source().moles().keySet());
        species.addAll(result.target().moles().keySet());
        for (CompositionData entry : species) {
            double out = sourceBefore.moles().getOrDefault(entry, 0.0)
                    - result.source().moles().getOrDefault(entry, 0.0);
            double in = result.target().moles().getOrDefault(entry, 0.0)
                    - targetBefore.moles().getOrDefault(entry, 0.0);
            assertTrue(out >= 0.0, label + " source gained " + entry.displayOrderKey());
            assertTrue(in >= 0.0, label + " target lost " + entry.displayOrderKey());
            assertEquals(out, in, fixtureTolerance(out, in), label + " mole closure");
        }
        double outVolume = sourceBefore.volume() - result.source().volume();
        double inVolume = result.target().volume() - targetBefore.volume();
        assertTrue(outVolume >= 0.0, label + " source volume gained");
        assertTrue(inVolume >= 0.0, label + " target volume lost");
        assertEquals(outVolume, inVolume, fixtureTolerance(outVolume, inVolume),
                label + " volume closure");
        System.out.println("H1WbFloatBoundary | liquid | " + label
                + " | srcBefore=V" + sourceBefore.volume() + ",m" + sourceBefore.moles()
                + " | tgtBefore=V" + targetBefore.volume() + ",m" + targetBefore.moles()
                + " | srcAfter=V" + result.source().volume() + ",m" + result.source().moles()
                + " | tgtAfter=V" + result.target().volume() + ",m" + result.target().moles()
                + " | outVolume=" + outVolume + " | inVolume=" + inVolume
                + " | volumeError=" + Math.abs(outVolume - inVolume));
    }

    @Test
    void contentCellZeroTinyNearCapacityAndFullBoundaries() {
        assertEquals(ContentCell.EMPTY, ContentCell.of(A, 0.0, 1.0));
        assertEquals(ContentCell.EMPTY, ContentCell.of(A, -1.0, 1.0));
        assertEquals(ContentCell.EMPTY, ContentCell.of(A, Double.NaN, 1.0));
        assertEquals(ContentCell.EMPTY, ContentCell.of(A, Double.POSITIVE_INFINITY, 1.0));
        assertEquals(ContentCell.EMPTY, ContentCell.of(A, 1.0, 0.0));
        assertEquals(ContentCell.EMPTY, ContentCell.of(A, 1.0, -1.0));

        ContentCell subnormalAmount = ContentCell.of(A, Double.MIN_VALUE, 1.0);
        assertFalse(subnormalAmount.empty());
        assertEquals(Double.MIN_VALUE, subnormalAmount.totalMoles());
        assertEquals(Double.MIN_VALUE, subnormalAmount.moles().get(A));
        assertFiniteNonNegative(subnormalAmount, "subnormal-amount");

        ContentCell subnormalVolume = new ContentCell(Double.MIN_VALUE, Map.of(A, 1.0), 300.0);
        assertEquals(Double.MIN_VALUE, subnormalVolume.volume());
        assertFalse(subnormalVolume.empty());
        assertFiniteNonNegative(subnormalVolume, "subnormal-volume");
        System.out.println("H1WbFloatBoundary | liquid | cell-subnormal"
                + " | amountCell=" + subnormalAmount
                + " | volumeCell=" + subnormalVolume);

        ContentCell base = cell(0.5, 300.0, A, 1.0);
        assertSame(base, base.add(A, 0.0, 0.25, 1.0).cell());
        assertSame(base, base.add(A, -0.0, 0.25, 1.0).cell());
        assertSame(base, base.add(A, -1.0, 0.25, 1.0).cell());
        assertSame(base, base.add(A, Double.NaN, 0.25, 1.0).cell());
        assertSame(base, base.add(A, Double.POSITIVE_INFINITY, 0.25, 1.0).cell());
        assertSame(base, base.add(A, 1.0, 0.0, 1.0).cell());
        assertSame(base, base.add(A, 1.0, -1.0, 1.0).cell());
        assertSame(base, base.add(A, 1.0, Double.NaN, 1.0).cell());
        assertSame(base, base.add(A, 1.0, 0.25, Double.NaN).cell());

        ContentCell full = cell(1.0, 300.0, A, 1.0);
        ContentCell.Transfer fullReject = full.add(B, 1.0e-6, 1.0e-6, 1.0);
        assertSame(full, fullReject.cell());
        assertEquals(1.0e-6, fullReject.rejectedVolume());
        assertEquals(1.0e-6, fullReject.rejectedMoles().get(B));
        assertEquals(1.0, fullReject.cell().totalMoles());
        System.out.println("H1WbFloatBoundary | liquid | cell-full-reject"
                + " | request=" + 1.0e-6 + " | rejectedVolume=" + fullReject.rejectedVolume()
                + " | rejectedMoles=" + fullReject.rejectedMoles().get(B));

        ContentCell almostFull = new ContentCell(Math.nextDown(1.0), Map.of(), 300.0);
        ContentCell.Transfer fill = almostFull.add(A, 1.0, 1.0, 1.0);
        assertEquals(1.0, fill.cell().volume());
        assertEquals(EXACT_TINY, fill.cell().moles().get(A));
        assertEquals(Math.nextDown(1.0), fill.rejectedVolume());
        assertEquals(Math.nextDown(1.0), fill.rejectedMoles().get(A));
        assertEquals(1.0, fill.cell().moles().get(A) + fill.rejectedMoles().get(A));
        assertEquals(1.0, fill.cell().volume());
        assertFiniteNonNegative(fill.cell(), "near-capacity");
        System.out.println("H1WbFloatBoundary | liquid | cell-near-capacity"
                + " | free=" + EXACT_TINY + " | acceptedMoles=" + fill.cell().moles().get(A)
                + " | rejectedVolume=" + fill.rejectedVolume()
                + " | rejectedMoles=" + fill.rejectedMoles().get(A)
                + " | moleError=" + Math.abs(fill.cell().moles().get(A)
                + fill.rejectedMoles().get(A) - 1.0));

        ContentCell.Transfer exactFree = almostFull.add(A, 1.0, EXACT_TINY, 1.0);
        assertEquals(1.0, exactFree.cell().volume());
        assertEquals(1.0, exactFree.cell().moles().get(A));
        assertEquals(0.0, exactFree.rejectedVolume());
        assertTrue(exactFree.rejectedMoles().isEmpty());

        ContentCell one = cell(1.0, 300.0, A, 1.0);
        assertEquals(one, one.remove(0.0));
        assertEquals(one, one.remove(-1.0));
        assertEquals(one, one.remove(Double.NaN));
        assertEquals(one, one.remove(Double.POSITIVE_INFINITY));
        assertEquals(one, one.remove(Double.MIN_VALUE));
        ContentCell emptied = one.remove(2.0);
        assertTrue(emptied.empty());
        assertEquals(0.0, emptied.volume());
        assertTrue(emptied.moles().isEmpty());
        System.out.println("H1WbFloatBoundary | liquid | cell-remove-subnormal"
                + " | before=" + one + " | afterSubnormal=" + one.remove(Double.MIN_VALUE)
                + " | emptied=" + emptied);
    }

    @Test
    void liquidTransferZeroTinyAndUnrepresentableBoundaries() {
        ContentCell source = cell(1.0, 300.0, A, 1.0);
        ContentCell target = empty(310.0);
        for (double request : new double[]{0.0, -0.0, -1.0, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            assertNull(LiquidTransfer.plan(null, source, target, request, 1.0));
        }
        assertNull(LiquidTransfer.plan(null, empty(300.0), target, 0.5, 1.0));
        ContentCell fullTarget = cell(1.0, 310.0, A, 1.0);
        assertNull(LiquidTransfer.plan(null, source, fullTarget, 0.5, 1.0));
        assertNull(LiquidTransfer.plan(null, source, target, 0.5, 0.0));
        assertNull(LiquidTransfer.plan(null, source, target, Double.MIN_VALUE, 1.0));
        assertNull(LiquidTransfer.plan(null, source, target, NON_REPRESENTABLE_TINY, 1.0));
        System.out.println("H1WbFloatBoundary | liquid | transfer-reject"
                + " | request=MIN_VALUE/1e-16/0/negative/NaN/infinite/full-target"
                + " | accepted=false");

        var exact = LiquidTransfer.plan(null, source, target, EXACT_TINY, 1.0);
        assertNotNull(exact);
        assertEquals(new ContentCell(Math.nextDown(1.0), Map.of(A, Math.nextDown(1.0)), 300.0),
                exact.source());
        assertEquals(new ContentCell(EXACT_TINY, Map.of(A, EXACT_TINY), 300.0), exact.target());
        assertClosed("transfer-exact-tiny", source, target, exact);

        ContentCell traceSource = cell(1.0, 300.0, A, 2.0);
        var trace = LiquidTransfer.plan(null, traceSource, target, 1.0e-6, 1.0);
        assertNotNull(trace);
        assertClosed("transfer-tiny-1e-6", traceSource, target, trace);
        assertEquals(1.0e-6, trace.target().volume(), fixtureTolerance(1.0e-6, 1.0e-6));
        assertEquals(2.0e-6, trace.target().moles().get(A), fixtureTolerance(2.0e-6, 2.0e-6));
    }

    @Test
    void liquidTransferNearCapacityAndCreditCollision() {
        ContentCell source = cell(1.0, 300.0, A, 1.0);
        ContentCell nearFull = cell(Math.nextDown(1.0), 310.0, A, 0.5);
        var accepted = LiquidTransfer.plan(null, source, nearFull, 1.0, 1.0);
        assertNotNull(accepted);
        assertEquals(1.0, accepted.target().volume());
        assertEquals(0.5 + EXACT_TINY, accepted.target().moles().get(A));
        assertEquals(Math.nextDown(1.0), accepted.source().volume());
        assertEquals(Math.nextDown(1.0), accepted.source().moles().get(A));
        assertClosed("near-capacity-exact", source, nearFull, accepted);

        ContentCell collision = cell(Math.nextDown(1.0), 310.0, A, 1.0);
        assertNull(LiquidTransfer.plan(null, source, collision, 1.0, 1.0));
        assertNull(LiquidTransfer.plan(null, source, collision, 1.0, 1.0));
        assertEquals(1.0, collision.moles().get(A));
        assertEquals(Math.nextDown(1.0), collision.volume());
        System.out.println("H1WbFloatBoundary | liquid | near-capacity-collision"
                + " | sourceMoles=1.0 | targetMoles=1.0 | targetVolume=" + collision.volume()
                + " | movedVolume=" + EXACT_TINY + " | accepted=false");

        ContentCell unrelated = cell(Math.nextDown(1.0), 310.0, B, 1.0);
        var preserved = LiquidTransfer.plan(null, source, unrelated, 1.0, 1.0);
        assertNotNull(preserved);
        assertEquals(1.0, preserved.target().volume());
        assertEquals(1.0, preserved.target().moles().get(B));
        assertEquals(EXACT_TINY, preserved.target().moles().get(A));
        assertEquals(Math.nextDown(1.0), preserved.source().moles().get(A));
        assertClosed("near-capacity-unrelated", source, unrelated, preserved);
    }

    @Test
    void liquidTransferRepeatedStepsConserveInventory() {
        ContentCell source = cell(1.0, 300.0, A, 1.0);
        ContentCell target = empty(310.0);
        double[] requests = {0.5, 0.25, 0.25};
        for (int index = 0; index < requests.length; index++) {
            var step = LiquidTransfer.plan(null, source, target, requests[index], 1.0);
            assertNotNull(step);
            assertClosed("multi-step-" + (index + 1) + "-request-" + requests[index],
                    source, target, step);
            source = step.source();
            target = step.target();
        }
        assertTrue(source.empty());
        assertEquals(1.0, target.volume());
        assertEquals(1.0, target.moles().get(A));
        System.out.println("H1WbFloatBoundary | liquid | multi-step-final | source=" + source
                + " | target=" + target);

        ContentCell tinySource = cell(1.0, 300.0, A, 1.0);
        ContentCell tinyTarget = empty(310.0);
        double cumulativeOut = 0.0;
        double cumulativeIn = 0.0;
        for (int stepIndex = 1; stepIndex <= 8; stepIndex++) {
            var step = LiquidTransfer.plan(null, tinySource, tinyTarget, EXACT_TINY, 1.0);
            assertNotNull(step, "step " + stepIndex);
            assertClosed("repeat-tiny-" + stepIndex, tinySource, tinyTarget, step);
            double out = tinySource.volume() - step.source().volume();
            double in = step.target().volume() - tinyTarget.volume();
            double moleOut = tinySource.moles().getOrDefault(A, 0.0)
                    - step.source().moles().getOrDefault(A, 0.0);
            double moleIn = step.target().moles().getOrDefault(A, 0.0)
                    - tinyTarget.moles().getOrDefault(A, 0.0);
            cumulativeOut += out;
            cumulativeIn += in;
            System.out.println("H1WbFloatBoundary | liquid | repeat-tiny-" + stepIndex
                    + " | outVolume=" + out + " | inVolume=" + in
                    + " | volumeError=" + Math.abs(out - in)
                    + " | outMoles=" + moleOut + " | inMoles=" + moleIn
                    + " | moleError=" + Math.abs(moleOut - moleIn));
            tinySource = step.source();
            tinyTarget = step.target();
        }
        assertEquals(cumulativeOut, cumulativeIn,
                fixtureTolerance(cumulativeOut, cumulativeIn));
        System.out.println("H1WbFloatBoundary | liquid | repeat-tiny-final"
                + " | cumulativeOut=" + cumulativeOut + " | cumulativeIn=" + cumulativeIn
                + " | cumulativeError=" + Math.abs(cumulativeOut - cumulativeIn)
                + " | source=" + tinySource + " | target=" + tinyTarget);
    }
}
