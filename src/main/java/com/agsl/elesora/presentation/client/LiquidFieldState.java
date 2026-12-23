package com.agsl.elesora.presentation.client;

import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.client.Minecraft;

import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LiquidFieldState {
    private static volatile List<LiquidFieldPayload.Cell> cells = List.of();
    private static volatile Set<Long> positions = Set.of();
    private static volatile Set<Long> viewPositions = Set.of();
    private static volatile Map<Long, LiquidFieldPayload.Cell> indexed = Map.of();

    private LiquidFieldState() {
    }

    public static void accept(LiquidViewPayload payload) {
        if (payload == null || payload.view().cells().isEmpty()) {
            acceptCells(LiquidFieldPayload.EMPTY, Set.of());
            return;
        }
        Set<Long> views = new HashSet<>(payload.view().cells().size());
        for (var cell : payload.view().cells()) {
            views.add(cell.packedPos());
        }
        acceptCells(payload.fieldPayload(), Set.copyOf(views));
    }

    public static void accept(LiquidFieldPayload payload) {
        acceptCells(payload, Set.of());
    }

    private static void acceptCells(LiquidFieldPayload payload, Set<Long> views) {
        Set<Long> previous = positions;
        viewPositions = views;
        cells = payload.cells();
        Set<Long> next = new HashSet<>(cells.size());
        Map<Long, LiquidFieldPayload.Cell> byPosition = new HashMap<>();
        for (LiquidFieldPayload.Cell cell : cells) {
            long key = new BlockPos(cell.x(), cell.y(), cell.z()).asLong();
            next.add(key);
            byPosition.put(key, cell);
        }
        indexed = Map.copyOf(byPosition);
        positions = Set.copyOf(next);
        Set<SectionPos> dirty = new HashSet<>();
        for (long pos : previous) {
            if (!next.contains(pos)) {
                dirty.add(SectionPos.of(BlockPos.of(pos)));
            }
        }
        for (long pos : next) {
            if (!previous.contains(pos)) {
                dirty.add(SectionPos.of(BlockPos.of(pos)));
            }
        }
        var renderer = Minecraft.getInstance().levelRenderer;
        for (SectionPos section : dirty) {
            renderer.setSectionDirtyWithNeighbors(section.x(), section.y(), section.z());
        }
    }

    public static void clear() {
        cells = List.of();
        positions = Set.of();
        viewPositions = Set.of();
        indexed = Map.of();
    }

    public static boolean isView(BlockPos pos) {
        return pos != null && viewPositions.contains(pos.asLong());
    }

    public static List<LiquidFieldPayload.Cell> cells() {
        return cells;
    }

    public static boolean skipVanillaWater(boolean ledgerCell, boolean naturalContained,
                                           boolean ownLiquidBlock) {
        return (ledgerCell || naturalContained) && !ownLiquidBlock;
    }

    public static LiquidFieldPayload.Cell cellAt(BlockPos pos) {
        return indexed.get(pos.asLong());
    }

    public static boolean has(BlockPos pos) {
        return positions.contains(pos.asLong());
    }
}
