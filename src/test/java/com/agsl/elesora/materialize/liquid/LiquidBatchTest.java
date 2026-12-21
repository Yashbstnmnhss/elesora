package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.isotope.IsotopeParameters;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

class LiquidBatchTest {
    private static final CompositionData A = new CompositionData("a", List.of(new ElementCount(0, 1)));
    private static final CompositionData B = new CompositionData("b", List.of(new ElementCount(0, 1, 1)));
    private static IsotopeParameters previousIsotopes;

    @BeforeAll
    static void installIsotopes() {
        previousIsotopes = IsotopeParameters.get();
        IsotopeParameters.set(new IsotopeParameters(8, 8, 0.6, 0.95, 0.01, 0.25, 1.0, 0.2));
    }

    @AfterAll
    static void restoreIsotopes() {
        IsotopeParameters.set(previousIsotopes);
    }

    @Test
    void fourWayFlowDoesNotEmptyOrOverfillTheCenter() {
        var center = BlockPos.ZERO;
        var adjacent = List.of(center.west(), center.north(), center.south(), center.east());
        var outward = adjacent.stream().map(p -> new LiquidBatch.Request(center, p, 0.4, 1)).toList();
        var initial = Map.of(center, ContentCell.of(A, 5, 1));
        var next = LiquidBatch.spread(null, initial, outward);
        assertEquals(next, LiquidBatch.spread(null, initial, outward.reversed()));
        assertEquals(5, next.size());
        for (var cell : next.values()) {
            assertEquals(0.2, cell.volume(), 1e-12);
            assertEquals(1.0, cell.totalMoles(), 1e-12);
        }
        var inward = adjacent.stream().map(p -> new LiquidBatch.Request(p, center, 0.4, 1)).toList();
        var donors = new TreeMap<BlockPos, ContentCell>();
        adjacent.forEach(p -> donors.put(p, ContentCell.of(B, 5, 1)));
        var filled = LiquidBatch.spread(null, donors, inward);
        for (var cell : filled.values()) {
            assertEquals(0.8, cell.volume(), 1e-12);
            assertEquals(4.0, cell.totalMoles(), 1e-12);
        }
        var fall = new LiquidBatch.Request(center, center.below(), 1, 1);
        assertTrue(LiquidBatch.spread(null, initial, List.of(fall)).get(center).empty());
    }

    @Test
    void competingDonorsShareInitialSpaceAndNewArrivalsDoNotLeave() {
        var center = BlockPos.ZERO;
        var east = center.east();
        var west = center.west();
        var north = center.north();
        var initial = Map.of(east, ContentCell.of(A, 4, 1), west, ContentCell.of(A, 4, 1),
                center, ContentCell.of(B, 2, 0.5));
        var edges = List.of(new LiquidBatch.Request(west, center, 0.5, 1),
                new LiquidBatch.Request(east, center, 0.5, 1),
                new LiquidBatch.Request(center, north, 0.5, 1));
        var result = LiquidBatch.solve(null, initial, edges);
        assertEquals(result, LiquidBatch.solve(null, initial, edges.reversed()));
        assertEquals(Map.of(B, 2.0), result.get(north).moles());
        assertEquals(Map.of(A, 2.0), result.get(center).moles());
        assertEquals(3, result.get(east).totalMoles());
        assertEquals(3, result.get(west).totalMoles());
    }

    @Test
    void chunkEdgeRoundTripResumesFromInventoryWithoutReplayingDelivery() {
        BlockPos from = new BlockPos(15, 64, 0);
        BlockPos to = from.east();
        var field = new ContentField();
        field.put(from, new ContentCell(1, Map.of(A, 3.0, B, 0.125), 325));
        var paused = ContentField.load(field.save(new CompoundTag(), null), null);
        var request = new LiquidBatch.Request(from, to, 0.5, 0.5);
        paused.putAll(LiquidBatch.solve(null, paused.snapshot(), List.of(request)));
        var resumed = ContentField.load(paused.save(new CompoundTag(), null), null);
        assertEquals(paused.snapshot(), resumed.snapshot());
        assertEquals(0.0625, resumed.cell(to).moles().get(B));
        assertTrue(LiquidBatch.solve(null, resumed.snapshot(), List.of(request)).isEmpty());
        assertEquals(3.0, resumed.cell(from).moles().get(A) + resumed.cell(to).moles().get(A));
    }

    @Test
    void overSubscribedSourceIsLimitedAndFailureIsLocal() {
        var p = BlockPos.ZERO;
        var q = p.above();
        var initial = Map.of(p, ContentCell.of(B, 2, 1), q, ContentCell.of(A, 1, 1),
                q.east(), ContentCell.of(A, 1e30, 0.5));
        var result = LiquidBatch.solve(null, initial, List.of(
                new LiquidBatch.Request(p, p.east(), 1, 1),
                new LiquidBatch.Request(p, p.west(), 1, 1),
                new LiquidBatch.Request(q, q.east(), 0.5, 1)));
        assertTrue(result.get(p).empty());
        assertEquals(1, result.get(p.east()).totalMoles());
        assertEquals(1, result.get(p.west()).totalMoles());
        assertFalse(result.containsKey(q));
        assertFalse(result.containsKey(q.east()));
    }

    @Test
    void asymmetricSlopeConservesPerIdentityAndIgnoresRequestOrder() {
        ElementTable table = table();
        BlockPos a = BlockPos.ZERO;
        BlockPos b = a.east();
        BlockPos c = b.east();
        BlockPos d = c.east();
        var x = species("slope0", 0, 0, 2);
        var y = species("slope1", 1, 3, 1);
        var z = species("slope2", 0, 5, 2);
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(a, cell(1.0, 300.0, x, 2.0));
        initial.put(b, cell(0.7, 410.0, y, 1.1));
        initial.put(c, cell(0.3, 520.0, z, 0.9));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(a, b, 0.3, 1.0),
                new LiquidBatch.Request(b, c, 0.4, 1.0),
                new LiquidBatch.Request(c, d, 0.3, 1.0));
        Map<BlockPos, ContentCell> forward = LiquidBatch.spread(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.spread(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        evidence("SLOPE", initial, after);
        assertEquals(forward, reversed);
        assertEquals(0.85, at(after, a).volume(), 1.0e-12);
        assertEquals(0.65, at(after, b).volume(), 1.0e-12);
        assertEquals(0.35, at(after, c).volume(), 1.0e-12);
        assertEquals(0.15, at(after, d).volume(), 1.0e-12);
        assertEquals(Map.of(z, 0.45), at(after, d).moles());
        assertEquals(520.0, at(after, d).temperature(), 1.0e-12);
        assertConserved("SLOPE", table, initial, after);
    }

    @Test
    void fourWayConfluenceConservesPerIdentityAndHeat() {
        ElementTable table = table();
        BlockPos center = BlockPos.ZERO;
        var sc = species("center", 1, 2, 2);
        var sa = species("east", 0, 0, 2);
        var sb = species("west", 1, 5, 3);
        var sn = species("north", 0, 7, 2);
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(center, cell(0.3, 350.0, sc, 0.6));
        initial.put(center.east(), cell(1.0, 300.0, sa, 2.0));
        initial.put(center.west(), cell(0.8, 400.0, sb, 1.6));
        initial.put(center.north(), cell(0.6, 480.0, sn, 1.2));
        initial.put(center.south(), cell(0.45, 600.0, sa, 0.9));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(center.east(), center, 0.7, 1.0),
                new LiquidBatch.Request(center.west(), center, 0.5, 1.0),
                new LiquidBatch.Request(center.north(), center, 0.3, 1.0),
                new LiquidBatch.Request(center.south(), center, 0.15, 1.0));
        Map<BlockPos, ContentCell> forward = LiquidBatch.spread(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.spread(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        evidence("CONFLUENCE", initial, after);
        assertEquals(forward, reversed);
        ContentCell collected = at(after, center);
        assertEquals(0.63, collected.volume(), 1.0e-12);
        assertEquals(0.34, collected.moles().getOrDefault(sa, 0.0), 1.0e-12);
        assertEquals(0.2, collected.moles().getOrDefault(sb, 0.0), 1.0e-12);
        assertEquals(0.12, collected.moles().getOrDefault(sn, 0.0), 1.0e-12);
        assertEquals(0.6, collected.moles().getOrDefault(sc, 0.0), 1.0e-12);
        assertTrue(collected.temperature() > 350.0 && collected.temperature() < 600.0);
        assertEquals(0.86, at(after, center.east()).volume(), 1.0e-12);
        assertEquals(0.7, at(after, center.west()).volume(), 1.0e-12);
        assertEquals(0.54, at(after, center.north()).volume(), 1.0e-12);
        assertEquals(0.42, at(after, center.south()).volume(), 1.0e-12);
        assertConserved("CONFLUENCE", table, initial, after);
    }

    @Test
    void oneEighthFreeCapacityFillsExactlyAndRejectsNothing() {
        ElementTable table = table();
        BlockPos target = BlockPos.ZERO;
        BlockPos west = target.west();
        BlockPos east = target.east();
        var st = species("target", 0, 0, 2);
        var sw = species("westDonor", 0, 4, 2);
        var se = species("eastDonor", 1, 1, 1);
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(target, cell(0.875, 350.0, st, 1.75));
        initial.put(west, cell(1.0, 300.0, sw, 2.0));
        initial.put(east, cell(1.0, 450.0, se, 1.5));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(west, target, 0.5, 1.0),
                new LiquidBatch.Request(east, target, 0.75, 1.0));
        Map<BlockPos, ContentCell> forward = LiquidBatch.solve(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.solve(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        evidence("EIGHTH", initial, after);
        assertEquals(forward, reversed);
        ContentCell filled = at(after, target);
        assertEquals(1.0, filled.volume(), 1.0e-12);
        assertEquals(1.75, filled.moles().getOrDefault(st, 0.0), 1.0e-12);
        assertEquals(0.1, filled.moles().getOrDefault(sw, 0.0), 1.0e-12);
        assertEquals(0.1125, filled.moles().getOrDefault(se, 0.0), 1.0e-12);
        assertEquals(0.95, at(after, west).volume(), 1.0e-12);
        assertEquals(0.925, at(after, east).volume(), 1.0e-12);
        assertConserved("EIGHTH", table, initial, after);
    }

    @Test
    void spreadIntoCellWithOneEighthFreeNeverOverfills() {
        ElementTable table = table();
        BlockPos target = BlockPos.ZERO;
        var st = species("target", 0, 0, 2);
        var sa = species("donorA", 1, 2, 1);
        var sb = species("donorB", 0, 6, 2);
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(target, cell(0.875, 360.0, st, 1.75));
        initial.put(target.west(), cell(1.0, 310.0, sa, 1.0));
        initial.put(target.east(), cell(0.9375, 440.0, sb, 1.0));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(target.west(), target, 0.125, 1.0),
                new LiquidBatch.Request(target.east(), target, 0.0625, 1.0));
        Map<BlockPos, ContentCell> forward = LiquidBatch.spread(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.spread(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        assertEquals(forward, reversed);
        evidence("EIGHTH_SPREAD", initial, after);
        assertEquals(0.9375, at(after, target).volume(), 1.0e-12);
        assertTrue(at(after, target).volume() <= 1.0);
        assertConserved("EIGHTH_SPREAD", table, initial, after);
    }

    @Test
    void sameTickArrivalIsNotTransferredOutAgain() {
        ElementTable table = table();
        BlockPos a = BlockPos.ZERO;
        BlockPos b = a.east();
        BlockPos c = b.east();
        var up = species("upstream", 0, 0, 2);
        var mid = species("middle", 1, 4, 1);
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(a, cell(1.0, 300.0, up, 2.0));
        initial.put(b, cell(0.5, 500.0, mid, 1.0));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(a, b, 0.5, 1.0),
                new LiquidBatch.Request(b, c, 0.5, 1.0));
        Map<BlockPos, ContentCell> forward = LiquidBatch.spread(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.spread(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        evidence("SAME_TICK", initial, after);
        assertEquals(forward, reversed);
        ContentCell tail = at(after, c);
        assertEquals(0.25, tail.volume(), 1.0e-12);
        assertFalse(tail.moles().containsKey(up));
        assertEquals(0.5, tail.moles().getOrDefault(mid, 0.0), 1.0e-12);
        assertEquals(500.0, tail.temperature(), 1.0e-12);
        assertEquals(0.75, at(after, a).volume(), 1.0e-12);
        assertEquals(0.5, at(after, b).volume(), 1.0e-12);
        assertEquals(0.5, at(after, b).moles().getOrDefault(up, 0.0), 1.0e-12);
        assertEquals(0.5, at(after, b).moles().getOrDefault(mid, 0.0), 1.0e-12);
        assertConserved("SAME_TICK", table, initial, after);
    }

    @Test
    void rejectedComponentIsIsolatedFromDistantComponent() {
        ElementTable table = table();
        BlockPos rejectedFrom = BlockPos.ZERO;
        BlockPos rejectedTo = rejectedFrom.east();
        BlockPos distantFrom = rejectedFrom.south(4);
        BlockPos distantTo = distantFrom.east();
        var a = species("reject", 0, 0, 2);
        var b = species("distantA", 1, 5, 1);
        var c = species("distantB", 0, 3, 2);
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(rejectedFrom, cell(1.0, 300.0, a, 2.0));
        initial.put(rejectedTo, cell(0.5, 310.0, a, 1.0e30));
        initial.put(distantFrom, cell(1.0, 350.0, b, 2.0));
        initial.put(distantTo, cell(0.25, 450.0, c, 0.5));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(rejectedFrom, rejectedTo, 0.5, 1.0),
                new LiquidBatch.Request(distantFrom, distantTo, 0.5, 1.0));
        Map<BlockPos, ContentCell> forward = LiquidBatch.solve(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.solve(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        evidence("REJECTED_COMPONENT", initial, after);
        assertEquals(forward, reversed);
        assertFalse(forward.containsKey(rejectedFrom));
        assertFalse(forward.containsKey(rejectedTo));
        assertTrue(at(after, rejectedFrom).equals(at(initial, rejectedFrom)));
        assertTrue(at(after, rejectedTo).equals(at(initial, rejectedTo)));
        assertEquals(0.5, at(after, distantFrom).volume(), 1.0e-12);
        assertEquals(0.75, at(after, distantTo).volume(), 1.0e-12);
        assertEquals(1.0, at(after, distantTo).moles().getOrDefault(b, 0.0), 1.0e-12);
        assertConserved("REJECTED_COMPONENT", table, initial, after);
    }

    @Test
    void localPlanRejectionSkipsRequestButKeepsItsDemandShare() {
        ElementTable table = table();
        BlockPos target = BlockPos.ZERO;
        BlockPos bad = target.west();
        BlockPos good = target.east();
        var a = species("bad", 0, 0, 2);
        var trace = species("trace", 0, 1, 1);
        var b = species("good", 1, 6, 2);
        var c = species("existing", 0, 2, 2);
        Map<BlockPos, ContentCell> initial = new LinkedHashMap<>();
        initial.put(target, cell(0.5, 350.0, c, 1.0));
        initial.put(bad, new ContentCell(1.0, moles(a, 1.0, trace, Double.MIN_VALUE), 300.0));
        initial.put(good, cell(1.0, 400.0, b, 2.0));
        List<LiquidBatch.Request> requests = List.of(
                new LiquidBatch.Request(bad, target, 0.5, 1.0),
                new LiquidBatch.Request(good, target, 0.5, 1.0));
        Map<BlockPos, ContentCell> forward = LiquidBatch.solve(table, initial, requests);
        Map<BlockPos, ContentCell> reversed = LiquidBatch.solve(table, initial, requests.reversed());
        Map<BlockPos, ContentCell> after = apply(initial, forward);
        evidence("LOCAL_REJECT", initial, after);
        assertEquals(forward, reversed);
        assertFalse(forward.containsKey(bad));
        assertEquals(0.75, at(after, target).volume(), 1.0e-12);
        assertEquals(0.0, at(after, target).moles().getOrDefault(a, 0.0), 0.0);
        assertEquals(0.0, at(after, target).moles().getOrDefault(trace, 0.0), 0.0);
        assertEquals(0.5, at(after, target).moles().getOrDefault(b, 0.0), 1.0e-12);
        assertEquals(1.0, at(after, target).moles().getOrDefault(c, 0.0), 1.0e-12);
        assertEquals(0.75, at(after, good).volume(), 1.0e-12);
        assertConserved("LOCAL_REJECT", table, initial, after);
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 5, 9.0, 6, 7.0,
                        List.of(), false)));
    }

    private static CompositionData species(String label, int element, int variant, int count) {
        return new CompositionData(label, List.of(new ElementCount(element, variant, count)));
    }

    private static Map<CompositionData, Double> moles(Object... pairs) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            moles.put((CompositionData) pairs[index], (Double) pairs[index + 1]);
        }
        return moles;
    }

    private static ContentCell cell(double volume, double temperature, CompositionData species, double amount) {
        return new ContentCell(volume, moles(species, amount), temperature);
    }

    private static ContentCell cell(double volume, double temperature, Map<CompositionData, Double> moles) {
        return new ContentCell(volume, moles, temperature);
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

    private static Map<CompositionData, Double> totalMoles(Map<BlockPos, ContentCell> cells) {
        Map<CompositionData, Double> totals = new LinkedHashMap<>();
        for (ContentCell cell : cells.values()) {
            for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
                totals.merge(entry.getKey(), entry.getValue(), Double::sum);
            }
        }
        return totals;
    }

    private static double totalHeat(ElementTable table, Map<BlockPos, ContentCell> cells) {
        double total = 0.0;
        for (ContentCell cell : cells.values()) {
            if (!cell.empty()) {
                total += HeatCapacity.of(table, cell) * cell.temperature();
            }
        }
        return total;
    }

    private static void assertConserved(String label, ElementTable table,
                                        Map<BlockPos, ContentCell> before,
                                        Map<BlockPos, ContentCell> after) {
        TreeSet<BlockPos> positions = new TreeSet<>();
        positions.addAll(before.keySet());
        positions.addAll(after.keySet());
        double volumeBefore = 0.0;
        double volumeAfter = 0.0;
        Map<CompositionData, Double> speciesBefore = new LinkedHashMap<>();
        Map<CompositionData, Double> speciesAfter = new LinkedHashMap<>();
        double heatBefore = 0.0;
        double heatAfter = 0.0;
        for (BlockPos pos : positions) {
            ContentCell first = at(before, pos);
            ContentCell second = at(after, pos);
            volumeBefore += first.volume();
            volumeAfter += second.volume();
            first.moles().forEach((key, value) -> speciesBefore.merge(key, value, Double::sum));
            second.moles().forEach((key, value) -> speciesAfter.merge(key, value, Double::sum));
            if (!first.empty()) {
                heatBefore += HeatCapacity.of(table, first) * first.temperature();
            }
            if (!second.empty()) {
                heatAfter += HeatCapacity.of(table, second) * second.temperature();
            }
        }
        assertEquals(volumeBefore, volumeAfter, Math.max(1.0e-12, volumeBefore * 1.0e-9),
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
        assertEquals(heatBefore, heatAfter, Math.max(1.0e-9, Math.abs(heatBefore) * 1.0e-9),
                label + " heat closure");
        System.out.println("[P0-2] " + label + " volume " + volumeBefore + "->" + volumeAfter
                + " heat " + heatBefore + "->" + heatAfter + " moles " + describeTotals(speciesBefore)
                + " -> " + describeTotals(speciesAfter));
    }

    private static void evidence(String label, Map<BlockPos, ContentCell> before,
                                 Map<BlockPos, ContentCell> after) {
        TreeSet<BlockPos> positions = new TreeSet<>();
        positions.addAll(before.keySet());
        positions.addAll(after.keySet());
        for (BlockPos pos : positions) {
            System.out.println("[P0-2] " + label + " " + pos.toShortString()
                    + " before={" + describe(at(before, pos)) + "} after={"
                    + describe(at(after, pos)) + "}");
        }
    }

    private static String describe(ContentCell cell) {
        return "V=" + cell.volume() + " T=" + cell.temperature() + " moles=" + describeTotals(cell.moles());
    }

    private static String describeTotals(Map<CompositionData, Double> amounts) {
        StringBuilder builder = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<CompositionData, Double> entry : comparatorByKey(amounts).entrySet()) {
            if (!first) {
                builder.append(", ");
            }
            first = false;
            builder.append(entry.getKey().canonicalKey()).append('=').append(entry.getValue());
        }
        return builder.append('}').toString();
    }

    private static Map<CompositionData, Double> comparatorByKey(Map<CompositionData, Double> amounts) {
        java.util.Comparator<CompositionData> comparator =
                java.util.Comparator.comparing(CompositionData::canonicalKey);
        Map<CompositionData, Double> ordered = new TreeMap<>(comparator);
        ordered.putAll(amounts);
        return ordered;
    }
}
