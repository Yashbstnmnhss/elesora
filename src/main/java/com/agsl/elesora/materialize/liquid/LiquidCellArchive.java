package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

public final class LiquidCellArchive extends SavedData {
    private static final String NAME = "elesora_liquid_cells";
    private static final String CELLS = "cells";

    private final Map<Long, Double> heat = new TreeMap<>();

    public static LiquidCellArchive get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(LiquidCellArchive::new, LiquidCellArchive::load), NAME);
    }

    public static void update(ServerLevel level, BlockPos pos, double value) {
        if (level == null || pos == null) {
            return;
        }
        LiquidCellArchive data = get(level);
        data.heat.put(pos.asLong(), value);
        data.setDirty();
    }

    public static void remove(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }
        LiquidCellArchive data = get(level);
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
        LiquidCellArchive data = get(level);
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
        LiquidCellArchive data = get(level);
        data.heat.clear();
        data.setDirty();
    }

    public static int reconcile(ServerLevel level) {
        if (level == null) {
            return 0;
        }
        LiquidCellArchive data = get(level);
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
            if (!(blockEntity instanceof SubstanceLiquidBlockEntity holder)) {
                iterator.remove();
                changed = true;
                repaired++;
                continue;
            }
            if (table == null) {
                continue;
            }
            double expected = HeatCapacity.of(table, holder.cell())
                    * holder.cell().temperature();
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

    public static LiquidCellArchive load(CompoundTag tag, HolderLookup.Provider registries) {
        LiquidCellArchive data = new LiquidCellArchive();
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
