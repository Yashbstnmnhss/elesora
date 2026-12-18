package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class LiquidBatchTest {
    private static final CompositionData A = new CompositionData("a", List.of(new ElementCount(0, 1)));
    private static final CompositionData B = new CompositionData("b", List.of(new ElementCount(0, 1, 1)));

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
}
