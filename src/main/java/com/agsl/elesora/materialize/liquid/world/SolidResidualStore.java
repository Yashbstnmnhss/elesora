package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

public final class SolidResidualStore {
    private final TreeMap<BlockPos, PartialSolid> residuals = new TreeMap<>();

    public PartialSolid get(BlockPos pos) {
        return residuals.getOrDefault(pos, PartialSolid.EMPTY);
    }

    public void put(BlockPos pos, PartialSolid solid) {
        if (pos == null) {
            throw new IllegalArgumentException("Residual position is required");
        }
        if (solid == null || solid.empty()) {
            residuals.remove(pos);
            return;
        }
        residuals.put(pos.immutable(), solid);
    }

    public Map<BlockPos, PartialSolid> snapshot() {
        return Collections.unmodifiableMap(new TreeMap<>(residuals));
    }

    public int size() {
        return residuals.size();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Map.Entry<BlockPos, PartialSolid> entry : residuals.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putLong("pos", entry.getKey().asLong());
            item.put("content", FluidContentTag.write(entry.getValue().residual()));
            list.add(item);
        }
        tag.put("residuals", list);
        return tag;
    }

    public static SolidResidualStore load(CompoundTag tag) {
        SolidResidualStore store = new SolidResidualStore();
        if (tag == null) {
            return store;
        }
        ListTag list = tag.getList("residuals", Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag item = list.getCompound(index);
            FluidContent content = FluidContentTag.read(item.getCompound("content"));
            store.put(BlockPos.of(item.getLong("pos")), new PartialSolid(content));
        }
        return store;
    }
}
