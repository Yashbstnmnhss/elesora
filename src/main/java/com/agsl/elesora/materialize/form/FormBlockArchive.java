package com.agsl.elesora.materialize.form;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;

public final class FormBlockArchive extends SavedData {
    private static final String NAME = "elesora_form_cells";
    private static final String CELLS = "cells";

    private final Map<Long, Double> heat = new TreeMap<>();

    public static FormBlockArchive get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(FormBlockArchive::new, FormBlockArchive::load), NAME);
    }

    public static void update(ServerLevel level, BlockPos pos, double value) {
        if (level == null || pos == null) {
            return;
        }
        FormBlockArchive data = get(level);
        data.heat.put(pos.asLong(), value);
        data.setDirty();
    }

    public static void remove(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }
        FormBlockArchive data = get(level);
        if (data.heat.remove(pos.asLong()) != null) {
            data.setDirty();
        }
    }

    public static double heatAt(ServerLevel level, BlockPos pos) {
        return level == null || pos == null ? 0.0 : get(level).heat.getOrDefault(
                pos.asLong(), 0.0);
    }

    public static double unloadedHeat(ServerLevel level) {
        if (level == null) {
            return 0.0;
        }
        FormBlockArchive data = get(level);
        double total = 0.0;
        for (Map.Entry<Long, Double> entry : data.heat.entrySet()) {
            BlockPos pos = BlockPos.of(entry.getKey());
            if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null) {
                continue;
            }
            total += entry.getValue();
        }
        return total;
    }

    public static void clear(ServerLevel level) {
        if (level == null) {
            return;
        }
        FormBlockArchive data = get(level);
        data.heat.clear();
        data.setDirty();
    }

    public static int reconcile(ServerLevel level) {
        if (level == null) {
            return 0;
        }
        FormBlockArchive data = get(level);
        ElementTable table = ElementTableHolder.get();
        boolean changed = false;
        int repaired = 0;
        Iterator<Map.Entry<Long, Double>> iterator = data.heat.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, Double> entry = iterator.next();
            BlockPos pos = BlockPos.of(entry.getKey());
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                continue;
            }
            var blockEntity = chunk.getBlockEntity(pos);
            if (!(blockEntity instanceof FormBlockEntity holder) || holder.composition().empty()) {
                iterator.remove();
                changed = true;
                repaired++;
                continue;
            }
            if (table == null) {
                continue;
            }
            double expected = FormHeat.capacity(table, holder) * holder.temperature();
            if (Math.abs(expected - entry.getValue()) > 1.0e-6) {
                entry.setValue(expected);
                changed = true;
                repaired++;
            }
        }
        if (changed) {
            data.setDirty();
        }
        return repaired;
    }

    public static FormBlockArchive load(CompoundTag tag, HolderLookup.Provider registries) {
        FormBlockArchive data = new FormBlockArchive();
        ListTag list = tag.getList(CELLS, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            data.heat.put(entry.getLong("pos"), entry.getDouble("heat"));
        }
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag,
                                     HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<Long, Double> entry : heat.entrySet()) {
            CompoundTag value = new CompoundTag();
            value.putLong("pos", entry.getKey());
            value.putDouble("heat", entry.getValue());
            list.add(value);
        }
        tag.put(CELLS, list);
        return tag;
    }
}
