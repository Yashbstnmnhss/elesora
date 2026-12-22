package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LiquidWorld {
    private final TreeMap<Long, ChunkLiquidStore> chunks = new TreeMap<>();
    private long lastAppliedTransaction = 0L;

    public FluidContent cell(BlockPos position) {
        long chunk = new ChunkPos(position).toLong();
        ChunkLiquidStore store = chunks.get(chunk);
        return store == null ? FluidContent.EMPTY : store.cell(position);
    }

    public void put(BlockPos position, FluidContent content) {
        ChunkPos chunkPos = new ChunkPos(position);
        long chunk = chunkPos.toLong();
        if (content == null || content.empty()) {
            ChunkLiquidStore store = chunks.get(chunk);
            if (store != null) {
                store.remove(position);
                if (store.size() == 0) {
                    chunks.remove(chunk);
                }
            }
            return;
        }
        chunks.computeIfAbsent(chunk, ignored -> new ChunkLiquidStore(chunkPos)).put(position, content);
    }

    public Map<BlockPos, FluidContent> snapshot() {
        TreeMap<BlockPos, FluidContent> result = new TreeMap<>();
        for (ChunkLiquidStore store : chunks.values()) {
            result.putAll(store.snapshot());
        }
        return Collections.unmodifiableMap(result);
    }

    public int size() {
        int size = 0;
        for (ChunkLiquidStore store : chunks.values()) {
            size += store.size();
        }
        return size;
    }

    public long lastAppliedTransaction() {
        return lastAppliedTransaction;
    }

    public void apply(LiquidJournal.Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction is required");
        }
        List<LiquidJournal.Change> changes = LiquidJournal.sorted(transaction.changes());
        for (LiquidJournal.Change change : changes) {
            FluidContent current = cell(change.pos());
            if (current.equals(change.after())) {
                continue;
            }
            if (!current.equals(change.before())) {
                throw new IllegalStateException("Liquid journal conflict at " + change.pos()
                        + ": expected before state does not match");
            }
        }
        for (LiquidJournal.Change change : changes) {
            if (!cell(change.pos()).equals(change.after())) {
                put(change.pos(), change.after());
            }
        }
        lastAppliedTransaction = Math.max(lastAppliedTransaction, transaction.id());
    }

    public Map<BlockPos, FluidContent> commitChanges(Map<BlockPos, FluidContent> next) {
        Map<BlockPos, FluidContent> before = new TreeMap<>();
        Map<BlockPos, FluidContent> after = new TreeMap<>();
        if (next != null) {
            for (Map.Entry<BlockPos, FluidContent> entry : new TreeMap<>(next).entrySet()) {
                before.put(entry.getKey(), cell(entry.getKey()));
                after.put(entry.getKey(), entry.getValue() == null ? FluidContent.EMPTY : entry.getValue());
            }
        }
        LiquidJournal.Transaction transaction = LiquidJournal.capture(
                Math.max(lastAppliedTransaction + 1L, 1L), before, after);
        apply(transaction);
        return snapshot();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("last_transaction", lastAppliedTransaction);
        ListTag list = new ListTag();
        for (ChunkLiquidStore store : chunks.values()) {
            list.add(store.save());
        }
        tag.put("chunks", list);
        return tag;
    }

    public static LiquidWorld load(CompoundTag tag) {
        LiquidWorld world = new LiquidWorld();
        if (tag == null) {
            return world;
        }
        world.lastAppliedTransaction = tag.getLong("last_transaction");
        ListTag list = tag.getList("chunks", Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            ChunkLiquidStore store = ChunkLiquidStore.load(list.getCompound(index));
            world.chunks.put(store.pos().toLong(), store);
        }
        return world;
    }

    public List<ChunkPos> loadedChunks() {
        List<ChunkPos> positions = new ArrayList<>(chunks.size());
        for (ChunkLiquidStore store : chunks.values()) {
            positions.add(store.pos());
        }
        return List.copyOf(positions);
    }
}
