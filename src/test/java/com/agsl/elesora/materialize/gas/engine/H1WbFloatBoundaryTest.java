package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class H1WbFloatBoundaryTest {
    private static final double EXACT_TINY = 1.0 - Math.nextDown(1.0);
    private static final SpeciesIdentity TRACE_IDENTITY = new SpeciesIdentity(
            List.of(new ElementCount(0, 1)), Optional.of(11L));
    private static final GasSubstance TRACE_GAS = new GasSubstance(
            TRACE_IDENTITY, "A", 0xFF0000, 0.5);

    private static double documentedTolerance(double first, double second) {
        return 1.0e-12 + 1.0e-9 * Math.max(Math.abs(first), Math.abs(second));
    }

    private static void assertNodesSafe(GasGrid grid, String label) {
        for (GasGrid.Node node : grid.nodes()) {
            assertTrue(Double.isFinite(node.amount()), label + " node finite");
            assertTrue(node.amount() >= 0.0, label + " node nonnegative");
            double sum = 0.0;
            for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
                double moles = entry.getValue().moles();
                assertTrue(Double.isFinite(moles), label + " parcel finite");
                assertTrue(moles > 0.0, label + " parcel positive");
                sum += moles;
            }
            assertEquals(node.amount(), sum, 1.0e-12, label + " node parts sum");
        }
        assertTrue(Double.isFinite(grid.totalMoles()), label + " total finite");
        assertTrue(grid.totalMoles() >= 0.0, label + " total nonnegative");
    }

    @Test
    void depositZeroTinyAndSubnormalBoundaries() {
        GasGrid grid = new GasGrid();
        grid.setBudget(16);
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(), 300.0));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, 0.0), 300.0));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, -0.0), 300.0));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, -1.0), 300.0));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, Double.NaN), 300.0));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, Double.POSITIVE_INFINITY), 300.0));
        assertFalse(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, Double.NEGATIVE_INFINITY), 300.0));
        Map<GasSubstance, Double> mixedInvalid = new LinkedHashMap<>();
        mixedInvalid.put(TRACE_GAS, 1.0);
        mixedInvalid.put(GasSubstance.synthetic(0x00FF00, 0.7), -1.0);
        assertFalse(grid.tryDeposit(0, 0, 0, mixedInvalid, 300.0));
        assertNull(grid.nodeAt(0, 0, 0));
        assertEquals(0.0, grid.totalMoles());

        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, Double.MIN_VALUE), 300.0));
        var node = grid.nodeAt(0, 0, 0);
        assertNotNull(node);
        assertEquals(Double.MIN_VALUE, node.amount());
        assertEquals(Double.MIN_VALUE, node.parts().get(TRACE_GAS).moles());
        assertEquals(Double.MIN_VALUE, grid.totalMoles());
        grid.setDecay(0.0);
        double initial = grid.totalMoles();
        for (int tick = 1; tick <= 8; tick++) {
            grid.tick(300.0, (GasGrid.Conductance) null);
            assertNodesSafe(grid, "subnormal-tick-" + tick);
            System.out.println("H1WbFloatBoundary | gas | subnormal-tick-" + tick
                    + " | total=" + grid.totalMoles()
                    + " | error=" + (grid.totalMoles() - initial)
                    + " | nodes=" + grid.size());
        }
        assertEquals(Double.MIN_VALUE, grid.totalMoles());
        assertEquals(1, grid.size());
        System.out.println("H1WbFloatBoundary | gas | deposit-zero-tiny | zeroRejected=true"
                + " | subnormalAccepted=" + Double.MIN_VALUE + " | node=" + node);
    }

    @Test
    void tinyPositiveDepositsStayNonnegativeAndBoundedAcrossTicks() {
        double[] amounts = {1.0e-10, 1.0e-6, 1.0e-5, 0.004};
        for (double amount : amounts) {
            GasGrid grid = new GasGrid();
            grid.setBudget(64);
            grid.setDecay(0.0);
            assertTrue(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, amount), 300.0));
            double initial = grid.totalMoles();
            assertEquals(amount, initial);
            double maxAbsoluteError = 0.0;
            for (int tick = 1; tick <= 8; tick++) {
                grid.tick(300.0, (GasGrid.Conductance) null);
                assertNodesSafe(grid, "tiny-" + amount + "-tick-" + tick);
                double error = Math.abs(grid.totalMoles() - initial);
                maxAbsoluteError = Math.max(maxAbsoluteError, error);
                assertTrue(error <= documentedTolerance(initial, grid.totalMoles()),
                        "tiny " + amount + " tick " + tick + " error " + error);
            }
            System.out.println("H1WbFloatBoundary | gas | tiny-ticks"
                    + " | input=" + amount + " | totalAfter=" + grid.totalMoles()
                    + " | maxAbsoluteError=" + maxAbsoluteError
                    + " | nodes=" + grid.size() + " | floatBits=" + Double.doubleToLongBits(initial));
        }
    }

    @Test
    void absorbTinyExactUnrepresentableAndOverdrawBoundaries() {
        GasGrid exactGrid = new GasGrid();
        assertTrue(exactGrid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, 1.0), 300.0));
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        double first = exactGrid.absorbIdentity(0.5, 0.5, 0.5, 1.0, TRACE_IDENTITY,
                EXACT_TINY, collected);
        assertEquals(EXACT_TINY, first);
        assertEquals(EXACT_TINY, collected.get(TRACE_GAS));
        assertEquals(Math.nextDown(1.0), exactGrid.nodeAt(0, 0, 0).amount());
        assertEquals(Math.nextDown(1.0), exactGrid.nodeAt(0, 0, 0).parts().get(TRACE_GAS).moles());
        assertNodesSafe(exactGrid, "absorb-exact-tiny");

        double cumulative = first;
        for (int step = 2; step <= 8; step++) {
            Map<GasSubstance, Double> stepCollected = new LinkedHashMap<>();
            double taken = exactGrid.absorbIdentity(0.5, 0.5, 0.5, 1.0, TRACE_IDENTITY,
                    EXACT_TINY, stepCollected);
            assertEquals(EXACT_TINY, taken);
            assertEquals(EXACT_TINY, stepCollected.get(TRACE_GAS));
            cumulative += taken;
            assertEquals(1.0 - step * EXACT_TINY, exactGrid.nodeAt(0, 0, 0).amount());
            assertNodesSafe(exactGrid, "absorb-exact-tiny-" + step);
            System.out.println("H1WbFloatBoundary | gas | absorb-exact-tiny-" + step
                    + " | taken=" + taken + " | nodeAfter=" + exactGrid.nodeAt(0, 0, 0).amount()
                    + " | cumulative=" + cumulative);
        }
        double remaining = exactGrid.nodeAt(0, 0, 0).amount();
        Map<GasSubstance, Double> lastCollected = new LinkedHashMap<>();
        double last = exactGrid.absorbIdentity(0.5, 0.5, 0.5, 1.0, TRACE_IDENTITY,
                remaining, lastCollected);
        assertEquals(remaining, last);
        assertEquals(remaining, lastCollected.get(TRACE_GAS));
        assertEquals(1.0, cumulative + last);
        assertNull(exactGrid.nodeAt(0, 0, 0));
        assertEquals(0.0, exactGrid.totalMoles());
        System.out.println("H1WbFloatBoundary | gas | absorb-tiny-final"
                + " | lastTaken=" + last + " | cumulativePlusLast=" + (cumulative + last));

        GasGrid overdrawGrid = new GasGrid();
        assertTrue(overdrawGrid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, 1.0e-6), 300.0));
        Map<GasSubstance, Double> overdrawCollected = new LinkedHashMap<>();
        double overdrawReturned = overdrawGrid.absorbIdentity(0.5, 0.5, 0.5, 1.0,
                TRACE_IDENTITY, 1.0, overdrawCollected);
        assertNull(overdrawGrid.nodeAt(0, 0, 0));
        assertEquals(1.0e-6, overdrawCollected.get(TRACE_GAS));
        assertTrue(overdrawReturned >= 0.0 && Double.isFinite(overdrawReturned));
        assertTrue(Math.abs(overdrawReturned - 1.0e-6)
                        <= documentedTolerance(overdrawReturned, 1.0e-6),
                "overdraw return " + overdrawReturned);
        System.out.println("H1WbFloatBoundary | gas | absorb-overdraw"
                + " | inventory=" + 1.0e-6 + " | request=1.0"
                + " | collected=" + overdrawCollected.get(TRACE_GAS)
                + " | returned=" + overdrawReturned
                + " | error=" + Math.abs(overdrawReturned - 1.0e-6));

        GasGrid unrepresentableGrid = new GasGrid();
        assertTrue(unrepresentableGrid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, 1.0e-6), 300.0));
        for (double request : new double[]{0.0, -0.0, -1.0, Double.NaN,
                Double.POSITIVE_INFINITY, 1.0e-18}) {
            Map<GasSubstance, Double> block = new LinkedHashMap<>();
            double taken = unrepresentableGrid.absorbIdentity(0.5, 0.5, 0.5, 1.0,
                    TRACE_IDENTITY, request, block);
            assertEquals(0.0, taken, "request " + request);
            assertTrue(block.isEmpty(), "request " + request);
            assertEquals(1.0e-6, unrepresentableGrid.nodeAt(0, 0, 0).amount());
            assertEquals(1.0e-6, unrepresentableGrid.totalMoles());
        }
        System.out.println("H1WbFloatBoundary | gas | absorb-unrepresentable"
                + " | inventory=1e-6 | request=1e-18/0/negative/NaN/infinite"
                + " | taken=0.0 | nodeAfter=1e-6");
    }

    @Test
    void absorbHugeRequestDoesNotReportZeroForRemovedInventory() {
        GasGrid grid = new GasGrid();
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(TRACE_GAS, 1.0e-6), 300.0));
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        double returned = grid.absorbIdentity(0.5, 0.5, 0.5, 1.0, TRACE_IDENTITY,
                1.0e16, collected);
        System.out.println("H1WbFloatBoundary | gas | absorb-huge-request-counterexample"
                + " | inventory=1e-6 | request=1e16 | nodeAfter=" + grid.nodeAt(0, 0, 0)
                + " | collected=" + collected.get(TRACE_GAS)
                + " | returned=" + returned
                + " | expectedRemoved=" + 1.0e-6
                + " | error=" + Math.abs(returned - 1.0e-6));
        assertNull(grid.nodeAt(0, 0, 0));
        assertEquals(1.0e-6, collected.get(TRACE_GAS));
        assertEquals(0.0, returned,
                "DEFECT for H1: request=1e16 removes inventory=1e-6 collected=1e-6 "
                        + "but absorbIdentity returns 0.0 because 1e16 - 1e-6 rounds to 1e16");
    }
}
