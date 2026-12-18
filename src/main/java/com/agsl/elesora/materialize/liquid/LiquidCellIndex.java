package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

public final class LiquidCellIndex {
    private static final Map<String, Set<Long>> POSITIONS = new ConcurrentHashMap<>();

    private static final Map<String, Set<Long>> RESUMING = new ConcurrentHashMap<>();

    static void loaded(ServerLevel level, BlockPos pos) {
        add(level, pos);
        RESUMING.computeIfAbsent(level.dimension().location().toString(),
                ignored -> ConcurrentHashMap.newKeySet()).add(pos.asLong());
    }

    static void resume(ServerLevel level) {
        var pending = RESUMING.remove(level.dimension().location().toString());
        if (pending == null) {
            return;
        }
        try {
            wakeLoaded(level, pending);
        } catch (RuntimeException failure) {
            RESUMING.computeIfAbsent(level.dimension().location().toString(),
                    ignored -> ConcurrentHashMap.newKeySet()).addAll(pending);
            throw failure;
        }
    }

    private static void wakeLoaded(ServerLevel level, Set<Long> pending) {
        Set<BlockPos> wake = new TreeSet<>();
        for (long raw : pending) {
            BlockPos pos = BlockPos.of(raw);
            wake.add(pos);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos other = pos.relative(direction);
                if ((other.getX() >> 4) != (pos.getX() >> 4) || (other.getZ() >> 4) != (pos.getZ() >> 4)) {
                    wake.add(other);
                }
            }
        }
        for (BlockPos pos : wake) {
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && !holder.cell().empty()) {
                if (pending.contains(pos.asLong())) {
                    holder.resumeInventory(level);
                }
                var fluid = level.getFluidState(pos).getType();
                level.scheduleTick(pos, fluid, fluid.getTickDelay(level));
            }
        }
    }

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
        List<ContentCell> cells = new ArrayList<>();
        forEachLoaded(level, (pos, cell) -> cells.add(cell));
        return cells;
    }

    static void forEachLoaded(ServerLevel level, BiConsumer<BlockPos, ContentCell> consumer) {
        if (level == null) {
            return;
        }
        Set<Long> positions = POSITIONS.get(level.dimension().location().toString());
        if (positions == null || positions.isEmpty()) {
            return;
        }
        for (Long raw : new TreeSet<>(positions)) {
            BlockPos pos = BlockPos.of(raw);
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4,
                    pos.getZ() >> 4);
            if (chunk == null) {
                continue;
            }
            if (chunk.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && !holder.cell().empty()) {
                consumer.accept(pos, holder.cell());
            }
        }
    }

    public static void clear() {
        POSITIONS.clear();
        RESUMING.clear();
    }
}
