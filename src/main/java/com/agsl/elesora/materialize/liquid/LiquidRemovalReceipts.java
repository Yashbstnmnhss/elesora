package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

final class LiquidRemovalReceipts {
    private static final String KEY = "elesora_liquid_removal";
    private static final int BUDGET = 64;
    private static final Map<ServerLevel, ArrayDeque<Receipt>> PENDING = new WeakHashMap<>();

    private record Receipt(BlockPos pos, long generation, long revision, boolean loaded) {
        String key() {
            return pos.asLong() + "/" + generation;
        }
    }

    private LiquidRemovalReceipts() {}

    static void record(ServerLevel level, BlockPos pos, LiquidJournal.State state) {
        if (state.revision() <= 0 || level.restoringBlockSnapshots || !level.hasChunkAt(pos)) {
            return;
        }
        var receipt = new Receipt(pos.immutable(), state.generation(), state.revision(), false);
        if (level.captureBlockSnapshots) {
            PENDING.computeIfAbsent(level, ignored -> new ArrayDeque<>()).addLast(receipt);
            return;
        }
        store(LiquidJournal.get(level), level.getChunkAt(pos), receipt);
    }

    private static void store(LiquidJournal journal, LevelChunk chunk, Receipt receipt) {
        if (!journal.retire(receipt.pos(), receipt.generation(), receipt.revision(), false)) {
            return;
        }
        CompoundTag book = chunk.getData(ElesoraComponents.EXCHANGES.get());
        CompoundTag entries = book.getCompound(KEY);
        CompoundTag row = new CompoundTag();
        row.putLong("pos", receipt.pos().asLong());
        row.putLong("generation", receipt.generation());
        row.putLong("revision", receipt.revision());
        entries.put(receipt.key(), row);
        book.put(KEY, entries);
        chunk.setUnsaved(true);
    }

    static void loaded(ServerLevel level, LevelChunk chunk) {
        if (!chunk.hasData(ElesoraComponents.EXCHANGES.get())) {
            return;
        }
        CompoundTag book = chunk.getData(ElesoraComponents.EXCHANGES.get());
        if (!book.contains(KEY, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag entries = book.getCompound(KEY);
        var queue = PENDING.computeIfAbsent(level, ignored -> new ArrayDeque<>());
        entries.getAllKeys().stream().sorted().forEach(key -> {
            CompoundTag row = entries.getCompound(key);
            if (!row.contains("pos", Tag.TAG_LONG) || !row.contains("generation", Tag.TAG_LONG)
                    || !row.contains("revision", Tag.TAG_LONG)) {
                return;
            }
            BlockPos pos = BlockPos.of(row.getLong("pos"));
            var receipt = new Receipt(pos, row.getLong("generation"), row.getLong("revision"), true);
            if (receipt.key().equals(key) && (pos.getX() >> 4) == chunk.getPos().x
                    && (pos.getZ() >> 4) == chunk.getPos().z) {
                queue.addLast(receipt);
            }
        });
    }

    static void recover(ServerLevel level) {
        var queue = PENDING.get(level);
        if (queue == null) {
            return;
        }
        var journal = LiquidJournal.get(level);
        for (int i = 0; i < BUDGET && !queue.isEmpty(); i++) {
            var receipt = queue.removeFirst();
            BlockPos pos = receipt.pos();
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                continue;
            }
            if (chunk.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && holder.recoveryState().generation() == receipt.generation()) {
                continue;
            }
            if (!receipt.loaded()) {
                store(journal, chunk, receipt);
                continue;
            }
            if (!chunk.hasData(ElesoraComponents.EXCHANGES.get())) {
                continue;
            }
            var entries = chunk.getData(ElesoraComponents.EXCHANGES.get()).getCompound(KEY);
            if (entries.getCompound(receipt.key()).getLong("revision") != receipt.revision()) {
                continue;
            }
            if (!journal.retire(pos, receipt.generation(), receipt.revision(), true)
                    && journal.canForget(pos, receipt.generation())) {
                entries.remove(receipt.key());
                chunk.setUnsaved(true);
            }
        }
        if (queue.isEmpty()) {
            PENDING.remove(level);
        }
    }
}
