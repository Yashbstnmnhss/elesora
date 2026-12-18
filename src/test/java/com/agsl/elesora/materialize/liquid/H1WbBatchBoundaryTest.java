package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbBatchBoundaryTest {
    private static final CompositionData TARGET = new CompositionData("target", List.of(new ElementCount(0, 1)));
    private static final CompositionData WEST = new CompositionData("westSource", List.of(new ElementCount(0, 2)));
    private static final CompositionData EAST = new CompositionData("eastSource", List.of(new ElementCount(1, 1)));

    @Test
    void competingSourcesShareInsufficientCapacityAndIgnoreRequestOrder() {
        ElementTable table = table();
        BlockPos target = BlockPos.ZERO;
        BlockPos west = target.west();
        BlockPos east = target.east();
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(target, cell(0.5, 350.0, TARGET, 1.0));
        initial.put(west, cell(1.0, 300.0, WEST, 2.0));
        initial.put(east, cell(1.0, 450.0, EAST, 1.5));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(west, target, 0.2, 1.0),
                new LiquidBatch.Request(east, target, 0.8, 1.0));
        Map<BlockPos, ContentCell> forward = LiquidBatch.solve(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.solve(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        evidence("D11_COMPETING", initial, after);
        assertEquals(forward, reversed);
        assertLedgerConserved("D11_COMPETING", initial, after);
        assertEquals(1.0, at(after, target).volume(), 1.0e-12);
        assertTrue(at(after, target).volume() <= 1.0);
        assertEquals(0.9, at(after, west).volume(), 1.0e-12);
        assertEquals(0.6, at(after, east).volume(), 1.0e-12);
        assertEquals(1.0, at(after, target).moles().getOrDefault(TARGET, 0.0), 1.0e-12);
        assertEquals(0.2, at(after, target).moles().getOrDefault(WEST, 0.0), 1.0e-12);
        assertEquals(0.6, at(after, target).moles().getOrDefault(EAST, 0.0), 1.0e-12);
        assertEquals(1.8, at(after, west).moles().getOrDefault(WEST, 0.0), 1.0e-12);
        assertEquals(0.9, at(after, east).moles().getOrDefault(EAST, 0.0), 1.0e-12);
    }

    @Test
    void spreadCompetingSourcesRespectSmallerCapacityAndIgnoreRequestOrder() {
        ElementTable table = table();
        BlockPos target = BlockPos.ZERO;
        BlockPos west = target.west();
        BlockPos east = target.east();
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(target, cell(0.5, 350.0, TARGET, 1.0));
        initial.put(west, cell(1.0, 300.0, WEST, 2.0));
        initial.put(east, cell(1.0, 450.0, EAST, 1.5));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(west, target, 0.5, 0.6),
                new LiquidBatch.Request(east, target, 0.5, 0.6));
        Map<BlockPos, ContentCell> forward = LiquidBatch.spread(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.spread(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        evidence("D11_SPREAD_COMPETING", initial, after);
        assertEquals(forward, reversed);
        assertLedgerConserved("D11_SPREAD_COMPETING", initial, after);
        assertEquals(0.6, at(after, target).volume(), 1.0e-12);
        assertTrue(at(after, target).volume() <= 0.6 + 1.0e-12);
        assertEquals(0.95, at(after, west).volume(), 1.0e-12);
        assertEquals(0.95, at(after, east).volume(), 1.0e-12);
        assertEquals(1.0, at(after, target).moles().getOrDefault(TARGET, 0.0), 1.0e-12);
        assertEquals(0.1, at(after, target).moles().getOrDefault(WEST, 0.0), 1.0e-12);
        assertEquals(0.075, at(after, target).moles().getOrDefault(EAST, 0.0), 1.0e-12);
        assertEquals(1.9, at(after, west).moles().getOrDefault(WEST, 0.0), 1.0e-12);
        assertEquals(1.425, at(after, east).moles().getOrDefault(EAST, 0.0), 1.0e-12);
    }

    @Test
    void solveFiltersNonFiniteVolumeAndCapacity() {
        ElementTable table = table();
        BlockPos from = BlockPos.ZERO;
        BlockPos to = from.east();
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(from, cell(1.0, 300.0, WEST, 2.0));
        List<LiquidBatch.Request> valid = List.of(new LiquidBatch.Request(from, to, 0.25, 1.0));
        Map<BlockPos, ContentCell> expected = LiquidBatch.solve(table, initial, valid);
        assertTrue(!expected.isEmpty());
        double[] invalid = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (double value : invalid) {
            assertTrue(LiquidBatch.solve(table, initial,
                    List.of(new LiquidBatch.Request(from, to, value, 1.0))).isEmpty());
            assertTrue(LiquidBatch.solve(table, initial,
                    List.of(new LiquidBatch.Request(from, to, 0.5, value))).isEmpty());
            assertTrue(LiquidBatch.solve(table, initial,
                    List.of(new LiquidBatch.Request(from, to, value, value))).isEmpty());
            assertEquals(expected, LiquidBatch.solve(table, initial, List.of(
                    new LiquidBatch.Request(from, to, value, 1.0),
                    new LiquidBatch.Request(from, to, 0.25, 1.0),
                    new LiquidBatch.Request(from, to, 0.5, value))));
        }
        System.out.println("[H1-WB-D10] nonfinite volume/capacity values=" + invalid.length + " filtered=true");
    }

    @Test
    void solveFiltersNonPositiveVolumeAndCapacity() {
        ElementTable table = table();
        BlockPos from = BlockPos.ZERO;
        BlockPos to = from.east();
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(from, cell(1.0, 300.0, WEST, 2.0));
        List<LiquidBatch.Request> valid = List.of(new LiquidBatch.Request(from, to, 0.25, 1.0));
        Map<BlockPos, ContentCell> expected = LiquidBatch.solve(table, initial, valid);
        assertTrue(!expected.isEmpty());
        double[] invalid = {0.0, -0.0, -1.0, -Double.MIN_VALUE};
        for (double value : invalid) {
            assertTrue(LiquidBatch.solve(table, initial,
                    List.of(new LiquidBatch.Request(from, to, value, 1.0))).isEmpty());
            assertTrue(LiquidBatch.solve(table, initial,
                    List.of(new LiquidBatch.Request(from, to, 0.5, value))).isEmpty());
            assertTrue(LiquidBatch.solve(table, initial,
                    List.of(new LiquidBatch.Request(from, to, value, value))).isEmpty());
            assertEquals(expected, LiquidBatch.solve(table, initial, List.of(
                    new LiquidBatch.Request(from, to, value, 1.0),
                    new LiquidBatch.Request(from, to, 0.25, 1.0),
                    new LiquidBatch.Request(from, to, 0.5, value))));
        }
        System.out.println("[H1-WB-D10] nonpositive volume/capacity values=" + invalid.length + " filtered=true");
    }

    @Test
    void solveFiltersSelfTransfersAndEmptyRequests() {
        ElementTable table = table();
        BlockPos from = BlockPos.ZERO;
        BlockPos to = from.east();
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(from, cell(1.0, 300.0, WEST, 2.0));
        LiquidBatch.Request self = new LiquidBatch.Request(from, from, 0.5, 1.0);
        assertTrue(LiquidBatch.solve(table, initial, List.of(self)).isEmpty());
        Map<BlockPos, ContentCell> expected = LiquidBatch.solve(table, initial,
                List.of(new LiquidBatch.Request(from, to, 0.25, 1.0)));
        assertTrue(!expected.isEmpty());
        assertEquals(expected, LiquidBatch.solve(table, initial, List.of(
                self, new LiquidBatch.Request(from, to, 0.25, 1.0))));
        assertTrue(LiquidBatch.solve(table, initial, List.of()).isEmpty());
        assertTrue(LiquidBatch.solve(table, Map.of(), List.of()).isEmpty());
        System.out.println("[H1-WB-D10] selfTransfer filtered=true emptyRequests accepted=true");
    }

    @Test
    void solveFiltersMalformedRequestsWithoutChangingValidOutcome() {
        ElementTable table = table();
        BlockPos a = BlockPos.ZERO;
        BlockPos b = a.east();
        BlockPos c = a.south(2);
        BlockPos d = c.east();
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(a, cell(1.0, 300.0, WEST, 2.0));
        initial.put(c, cell(1.0, 420.0, EAST, 1.5));
        List<LiquidBatch.Request> valid = List.of(
                new LiquidBatch.Request(a, b, 0.25, 1.0),
                new LiquidBatch.Request(c, d, 0.25, 1.0));
        Map<BlockPos, ContentCell> expected = LiquidBatch.solve(table, initial, valid);
        List<LiquidBatch.Request> mixed = List.of(
                new LiquidBatch.Request(a, b, Double.NaN, 1.0),
                new LiquidBatch.Request(a, b, 0.5, Double.POSITIVE_INFINITY),
                new LiquidBatch.Request(a, b, 0.0, 1.0),
                new LiquidBatch.Request(a, b, 0.5, -1.0),
                new LiquidBatch.Request(c, d, 0.5, 0.0),
                new LiquidBatch.Request(c, d, Double.NEGATIVE_INFINITY, 1.0),
                new LiquidBatch.Request(c, c, 0.5, 1.0),
                new LiquidBatch.Request(a, b, 0.25, 1.0),
                new LiquidBatch.Request(c, d, 0.25, 1.0));
        Map<BlockPos, ContentCell> result = LiquidBatch.solve(table, initial, mixed);
        assertEquals(expected, result);
        Map<BlockPos, ContentCell> after = apply(initial, result);
        evidence("D10_MIXED_FILTER", initial, after);
        assertLedgerConserved("D10_MIXED_FILTER", initial, after);
    }

    private static ElementTable table() {
        return new ElementTable(2468L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 6, 3.0, 4, 3.0,
                        List.of(), false)));
    }

    private static ContentCell cell(double volume, double temperature, CompositionData species, double amount) {
        return new ContentCell(volume, Map.of(species, amount), temperature);
    }

    private static ContentCell at(Map<BlockPos, ContentCell> cells, BlockPos pos) {
        return cells.getOrDefault(pos, ContentCell.EMPTY);
    }

    private static Map<BlockPos, ContentCell> apply(Map<BlockPos, ContentCell> before,
                                                     Map<BlockPos, ContentCell> updates) {
        Map<BlockPos, ContentCell> after = new TreeMap<>(before);
        for (Map.Entry<BlockPos, ContentCell> entry : updates.entrySet()) {
            if (entry.getValue().empty()) {
                after.remove(entry.getKey());
            } else {
                after.put(entry.getKey(), entry.getValue());
            }
        }
        return after;
    }

    private static void assertLedgerConserved(String label, Map<BlockPos, ContentCell> before,
                                              Map<BlockPos, ContentCell> after) {
        TreeSet<BlockPos> positions = new TreeSet<>();
        positions.addAll(before.keySet());
        positions.addAll(after.keySet());
        double volumeBefore = 0.0;
        double volumeAfter = 0.0;
        Map<CompositionData, Double> speciesBefore = new LinkedHashMap<>();
        Map<CompositionData, Double> speciesAfter = new LinkedHashMap<>();
        for (BlockPos pos : positions) {
            ContentCell first = at(before, pos);
            ContentCell second = at(after, pos);
            volumeBefore += first.volume();
            volumeAfter += second.volume();
            first.moles().forEach((key, value) -> speciesBefore.merge(key, value, Double::sum));
            second.moles().forEach((key, value) -> speciesAfter.merge(key, value, Double::sum));
        }
        for (ContentCell cell : after.values()) {
            assertTrue(Double.isFinite(cell.volume()) && cell.volume() >= 0.0, label + " nonnegative volume");
            for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
                assertTrue(Double.isFinite(entry.getValue()) && entry.getValue() > 0.0,
                        label + " nonnegative moles " + entry.getKey().canonicalKey());
            }
        }
        assertEquals(volumeBefore, volumeAfter,
                Math.max(1.0e-12, Math.max(Math.abs(volumeBefore), Math.abs(volumeAfter)) * 1.0e-9),
                label + " volume closure");
        TreeSet<CompositionData> keys = new TreeSet<>(
                (left, right) -> left.canonicalKey().compareTo(right.canonicalKey()));
        keys.addAll(speciesBefore.keySet());
        keys.addAll(speciesAfter.keySet());
        for (CompositionData key : keys) {
            double first = speciesBefore.getOrDefault(key, 0.0);
            double second = speciesAfter.getOrDefault(key, 0.0);
            assertEquals(first, second,
                    Math.max(1.0e-12, Math.max(Math.abs(first), Math.abs(second)) * 1.0e-9),
                    label + " species closure " + key.canonicalKey());
        }
        System.out.println("[H1-WB] " + label + " volume " + volumeBefore + "->" + volumeAfter
                + " species " + describeTotals(speciesBefore) + " -> " + describeTotals(speciesAfter));
    }

    private static void evidence(String label, Map<BlockPos, ContentCell> before,
                                 Map<BlockPos, ContentCell> after) {
        TreeSet<BlockPos> positions = new TreeSet<>();
        positions.addAll(before.keySet());
        positions.addAll(after.keySet());
        for (BlockPos pos : positions) {
            System.out.println("[H1-WB] " + label + " " + pos.toShortString()
                    + " before={" + describe(at(before, pos)) + "} after={"
                    + describe(at(after, pos)) + "}");
        }
    }

    private static String describe(ContentCell cell) {
        return "V=" + cell.volume() + " T=" + cell.temperature() + " moles=" + describeTotals(cell.moles());
    }

    private static String describeTotals(Map<CompositionData, Double> amounts) {
        Map<CompositionData, Double> ordered = new TreeMap<>(
                (left, right) -> left.canonicalKey().compareTo(right.canonicalKey()));
        ordered.putAll(amounts);
        StringBuilder builder = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<CompositionData, Double> entry : ordered.entrySet()) {
            if (!first) {
                builder.append(", ");
            }
            first = false;
            builder.append(entry.getKey().canonicalKey()).append('=').append(entry.getValue());
        }
        return builder.append('}').toString();
    }
}
