package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidFieldSyncTest {
    private static final CompositionData SPECIES = new CompositionData("H",
            List.of(new ElementCount(0, 2)));

    private static ContentCell cell(double temperature) {
        return new ContentCell(0.5, Map.of(SPECIES, 1.0), temperature);
    }

    @Test
    void syncPositionsCoversTheUnionOfAllChangedCenters() {
        Map<BlockPos, ContentCell> snapshot = new TreeMap<>();
        BlockPos first = new BlockPos(0, 0, 0);
        BlockPos boundary = new BlockPos(64, 0, 0);
        BlockPos outsideFirst = new BlockPos(65, 0, 0);
        BlockPos second = new BlockPos(200, 0, 0);
        BlockPos secondBoundary = new BlockPos(264, 0, 0);
        snapshot.put(first, cell(300.0));
        snapshot.put(boundary, cell(300.0));
        snapshot.put(outsideFirst, cell(300.0));
        snapshot.put(second, cell(300.0));
        snapshot.put(secondBoundary, cell(300.0));
        snapshot.put(new BlockPos(1, 0, 0), ContentCell.EMPTY);

        List<BlockPos> selected = LiquidFieldManager.syncPositions(snapshot,
                List.of(second, first, second));

        assertEquals(List.copyOf(new TreeSet<>(List.of(first, boundary, second,
                secondBoundary))), selected);
        assertTrue(selected.indexOf(first) < selected.indexOf(second));
        assertTrue(!selected.contains(outsideFirst));
        assertTrue(!selected.contains(new BlockPos(1, 0, 0)));
    }

    @Test
    void syncPositionsIsDeterministicRegardlessOfCenterOrder() {
        Map<BlockPos, ContentCell> snapshot = new TreeMap<>();
        BlockPos left = new BlockPos(-400, 10, 25);
        BlockPos right = new BlockPos(700, -30, -50);
        snapshot.put(left, cell(310.0));
        snapshot.put(new BlockPos(-390, 10, 25), cell(320.0));
        snapshot.put(right, cell(330.0));
        snapshot.put(new BlockPos(710, -30, -50), cell(340.0));

        List<BlockPos> forward = LiquidFieldManager.syncPositions(snapshot, List.of(left, right));
        List<BlockPos> reverse = LiquidFieldManager.syncPositions(snapshot, List.of(right, left));
        List<BlockPos> duplicate = LiquidFieldManager.syncPositions(snapshot,
                List.of(right, left, right, left));

        assertEquals(forward, reverse);
        assertEquals(forward, duplicate);
        assertEquals(4, forward.size());
    }

    @Test
    void syncPositionsExcludesDistantCellsAndEmptyCells() {
        Map<BlockPos, ContentCell> snapshot = new TreeMap<>();
        BlockPos center = new BlockPos(0, 0, 0);
        snapshot.put(center, cell(300.0));
        snapshot.put(new BlockPos(65, 0, 0), cell(300.0));
        snapshot.put(new BlockPos(0, 1, 0), ContentCell.EMPTY);

        List<BlockPos> selected = LiquidFieldManager.syncPositions(snapshot, List.of(center));

        assertEquals(List.of(center), selected);
        assertTrue(LiquidFieldManager.syncPositions(snapshot, List.of()).isEmpty());
    }
}
