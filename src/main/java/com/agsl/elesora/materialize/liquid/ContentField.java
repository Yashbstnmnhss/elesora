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

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class ContentField extends SavedData {
    private static final String NAME = "elesora_liquid";
    private static final String CELLS = "cells";

    private final Map<BlockPos, ContentCell> cells = new TreeMap<>();

    public static ContentField get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ContentField::new, ContentField::load), NAME);
    }

    public static CompoundTag writeCell(ContentCell cell) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("volume", cell.volume());
        tag.putDouble("temperature", cell.temperature());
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

    public static ContentCell readCell(CompoundTag tag) {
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
        double temperature = tag.contains("temperature")
                ? tag.getDouble("temperature") : HeatRules.Holder.get().standard();
        return new ContentCell(tag.getDouble("volume"), moles, temperature);
    }

    public static ContentField load(CompoundTag tag, HolderLookup.Provider registries) {
        ContentField field = new ContentField();
        ListTag list = tag.getList(CELLS, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            BlockPos pos = BlockPos.of(entry.getLong("pos"));
            field.cells.put(pos, readCell(entry));
        }
        return field;
    }

    public ContentCell cell(BlockPos pos) {
        return cells.getOrDefault(pos, ContentCell.EMPTY);
    }

    public void put(BlockPos pos, ContentCell cell) {
        if (cell == null || cell.empty()) {
            if (cells.remove(pos) != null) {
                setDirty();
            }
            return;
        }
        cells.put(pos.immutable(), cell);
        setDirty();
    }    public void putAll(Map<BlockPos, ContentCell> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        for (Map.Entry<BlockPos, ContentCell> entry : values.entrySet()) {
            put(entry.getKey(), entry.getValue());
        }
    }

    public Map<BlockPos, ContentCell> snapshot() {
        return Collections.unmodifiableMap(new TreeMap<>(cells));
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
        for (Map.Entry<BlockPos, ContentCell> entry : cells.entrySet()) {
            CompoundTag cell = writeCell(entry.getValue());
            cell.putLong("pos", entry.getKey().asLong());
            list.add(cell);
        }
        tag.put(CELLS, list);
        return tag;
    }
}
