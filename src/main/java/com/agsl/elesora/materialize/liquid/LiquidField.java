package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public final class LiquidField extends SavedData {
    private static final String NAME = "elesora_liquid";
    private static final String CELLS = "cells";

    private final Map<BlockPos, LiquidCell> cells = new TreeMap<>();

    public static LiquidField get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(LiquidField::new, LiquidField::load), NAME);
    }

    public static CompoundTag writeCell(LiquidCell cell) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("volume", cell.volume());
        ListTag species = new ListTag();
        for (Map.Entry<CompositionData, Double> part : cell.moles().entrySet()) {
            CompoundTag element = new CompoundTag();
            element.putString("formula", part.getKey().formula());
            element.putDouble("moles", part.getValue());
            ListTag counts = new ListTag();
            for (ElementCount count : part.getKey().counts()) {
                CompoundTag value = new CompoundTag();
                value.putInt("element", count.elementIndex());
                value.putInt("variant", count.variantId());
                value.putInt("count", count.count());
                counts.add(value);
            }
            element.put("counts", counts);
            species.add(element);
        }
        tag.put("species", species);
        return tag;
    }

    public static LiquidCell readCell(CompoundTag tag) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        ListTag species = tag.getList("species", Tag.TAG_COMPOUND);
        for (int s = 0; s < species.size(); s++) {
            CompoundTag part = species.getCompound(s);
            List<ElementCount> counts = new ArrayList<>();
            ListTag countList = part.getList("counts", Tag.TAG_COMPOUND);
            for (int c = 0; c < countList.size(); c++) {
                CompoundTag count = countList.getCompound(c);
                counts.add(new ElementCount(count.getInt("element"), count.getInt("variant"),
                        count.getInt("count")));
            }
            CompositionData data = new CompositionData(part.getString("formula"),
                    List.copyOf(counts));
            moles.put(data, part.getDouble("moles"));
        }
        return new LiquidCell(tag.getDouble("volume"), moles);
    }

    public static LiquidField load(CompoundTag tag, HolderLookup.Provider registries) {
        LiquidField field = new LiquidField();
        ListTag list = tag.getList(CELLS, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            BlockPos pos = BlockPos.of(entry.getLong("pos"));
            Map<CompositionData, Double> moles = new LinkedHashMap<>();
            ListTag species = entry.getList("species", Tag.TAG_COMPOUND);
            for (int s = 0; s < species.size(); s++) {
                CompoundTag part = species.getCompound(s);
                List<ElementCount> counts = new ArrayList<>();
                ListTag countList = part.getList("counts", Tag.TAG_COMPOUND);
                for (int c = 0; c < countList.size(); c++) {
                    CompoundTag count = countList.getCompound(c);
                    counts.add(new ElementCount(count.getInt("element"), count.getInt("variant"),
                            count.getInt("count")));
                }
                CompositionData data = new CompositionData(part.getString("formula"),
                        List.copyOf(counts));
                moles.put(data, part.getDouble("moles"));
            }
            field.cells.put(pos, new LiquidCell(entry.getDouble("volume"), moles));
        }
        return field;
    }

    public LiquidCell cell(BlockPos pos) {
        return cells.getOrDefault(pos, LiquidCell.EMPTY);
    }

    public void put(BlockPos pos, LiquidCell cell) {
        if (cell == null || cell.empty()) {
            if (cells.remove(pos) != null) {
                setDirty();
            }
            return;
        }
        cells.put(pos.immutable(), cell);
        setDirty();
    }

    public Map<BlockPos, LiquidCell> snapshot() {
        return Map.copyOf(cells);
    }

    public int size() {
        return cells.size();
    }

    public void clear() {
        cells.clear();
        setDirty();
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<BlockPos, LiquidCell> entry : cells.entrySet()) {
            CompoundTag cell = new CompoundTag();
            cell.putLong("pos", entry.getKey().asLong());
            cell.putDouble("volume", entry.getValue().volume());
            ListTag species = new ListTag();
            for (Map.Entry<CompositionData, Double> part : entry.getValue().moles().entrySet()) {
                CompoundTag element = new CompoundTag();
                element.putString("formula", part.getKey().formula());
                element.putDouble("moles", part.getValue());
                ListTag counts = new ListTag();
                for (ElementCount count : part.getKey().counts()) {
                    CompoundTag value = new CompoundTag();
                    value.putInt("element", count.elementIndex());
                    value.putInt("variant", count.variantId());
                    value.putInt("count", count.count());
                    counts.add(value);
                }
                element.put("counts", counts);
                species.add(element);
            }
            cell.put("species", species);
            list.add(cell);
        }
        tag.put(CELLS, list);
        return tag;
    }
}
