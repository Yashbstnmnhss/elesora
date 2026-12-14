package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

public final class LiquidCellIndex {
    private static final Map<String, Set<Long>> POSITIONS = new ConcurrentHashMap<>();

    private LiquidCellIndex() {
    }

    public static void add(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }
        POSITIONS.computeIfAbsent(level.dimension().location().toString(),
                ignored -> ConcurrentHashMap.newKeySet()).add(pos.asLong());
    }

    public static void remove(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }
        Set<Long> positions = POSITIONS.get(level.dimension().location().toString());
        if (positions != null) {
            positions.remove(pos.asLong());
        }
    }

    public static List<ContentCell> loadedCells(ServerLevel level) {
        if (level == null) {
            return List.of();
        }
        Set<Long> positions = POSITIONS.get(level.dimension().location().toString());
        if (positions == null || positions.isEmpty()) {
            return List.of();
        }
        List<ContentCell> cells = new ArrayList<>();
        for (Long raw : new TreeSet<>(positions)) {
            BlockPos pos = BlockPos.of(raw);
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4,
                    pos.getZ() >> 4);
            if (chunk == null) {
                continue;
            }
            if (chunk.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && !holder.cell().empty()) {
                cells.add(holder.cell());
            }
        }
        return cells;
    }

    public static void clear() {
        POSITIONS.clear();
    }
}
