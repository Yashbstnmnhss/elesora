package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public final class ChunkLiquidStore {
    private final ChunkPos pos;
    private final TreeMap<BlockPos, FluidContent> cells = new TreeMap<>();

    public ChunkLiquidStore(ChunkPos pos) {
        if (pos == null) {
            throw new IllegalArgumentException("Chunk position is required");
        }
        this.pos = pos;
    }

    public ChunkPos pos() {
        return pos;
    }

    public FluidContent cell(BlockPos position) {
        return cells.getOrDefault(position, FluidContent.EMPTY);
    }

    public boolean has(BlockPos position) {
        return cells.containsKey(position);
    }

    public void put(BlockPos position, FluidContent content) {
        if (position == null) {
            throw new IllegalArgumentException("Liquid position is required");
        }
        if (content == null || content.empty()) {
            cells.remove(position);
            return;
        }
        cells.put(position.immutable(), content);
    }

    public void remove(BlockPos position) {
        cells.remove(position);
    }

    public int size() {
        return cells.size();
    }

    public Map<BlockPos, FluidContent> snapshot() {
        return Collections.unmodifiableMap(new TreeMap<>(cells));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", pos.x);
        tag.putInt("z", pos.z);
        ListTag entries = new ListTag();
        for (Map.Entry<BlockPos, FluidContent> entry : cells.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putLong("pos", entry.getKey().asLong());
            item.put("content", FluidContentTag.write(entry.getValue()));
            entries.add(item);
        }
        tag.put("cells", entries);
        return tag;
    }

    public static ChunkLiquidStore load(CompoundTag tag) {
        if (tag == null) {
            throw new IllegalArgumentException("Chunk store tag is required");
        }
        ChunkPos pos = new ChunkPos(tag.getInt("x"), tag.getInt("z"));
        ChunkLiquidStore store = new ChunkLiquidStore(pos);
        ListTag entries = tag.getList("cells", Tag.TAG_COMPOUND);
        for (int index = 0; index < entries.size(); index++) {
            CompoundTag item = entries.getCompound(index);
            BlockPos position = BlockPos.of(item.getLong("pos"));
            FluidContent content = FluidContentTag.read(item.getCompound("content"));
            store.put(position, content);
        }
        return store;
    }
}
