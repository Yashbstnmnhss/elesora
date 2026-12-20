package com.agsl.elesora.materialize.form;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Files;
import java.util.Map;
import java.util.TreeMap;

public final class WorldFormUnits extends SavedData {
    private static final String NAME = "elesora_form_units";
    private String basis;
    private Map<ResourceLocation, Integer> units = Map.of();

    private WorldFormUnits() {
    }

    public static WorldFormUnits get(ServerLevel level) {
        var server = level.getServer();
        var file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(NAME + ".dat");
        Factory<WorldFormUnits> factory = new Factory<>(() -> {
            if (!Files.notExists(file)) {
                throw new IllegalStateException("Refusing to overwrite unreadable form units " + file);
            }
            return new WorldFormUnits();
        }, WorldFormUnits::load, DataFixTypes.LEVEL);
        return server.overworld().getDataStorage().computeIfAbsent(factory, NAME);
    }

    private static WorldFormUnits load(CompoundTag tag, HolderLookup.Provider provider) {
        if (!tag.contains("version", Tag.TAG_INT) || tag.getInt("version") != 1
                || !tag.contains("basis", Tag.TAG_STRING) || tag.getString("basis").isBlank()
                || !(tag.get("forms") instanceof ListTag list) || list.isEmpty()
                || list.size() > 4096 || list.getElementType() != Tag.TAG_COMPOUND) {
            throw new IllegalArgumentException("Invalid world form units");
        }
        Map<ResourceLocation, Integer> entries = new TreeMap<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag row = list.getCompound(i);
            ResourceLocation id = row.contains("id", Tag.TAG_STRING)
                    ? ResourceLocation.tryParse(row.getString("id")) : null;
            if (id == null || !row.contains("units", Tag.TAG_INT) || row.getInt("units") <= 0
                    || entries.put(id, row.getInt("units")) != null) {
                throw new IllegalArgumentException("Invalid world form unit entry");
            }
        }
        WorldFormUnits data = new WorldFormUnits();
        data.basis = tag.getString("basis");
        data.units = Map.copyOf(entries);
        return data;
    }

    public boolean initialize(String fingerprint, Map<ResourceLocation, Integer> values) {
        if (basis != null || fingerprint == null || fingerprint.isBlank() || fingerprint.length() > 128
                || values == null || values.isEmpty() || values.size() > 4096
                || values.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getValue() == null || entry.getValue() <= 0)) {
            return false;
        }
        basis = fingerprint;
        units = Map.copyOf(values);
        setDirty();
        return true;
    }

    public boolean present() {
        return basis != null;
    }

    public boolean compatible(String fingerprint) {
        return basis != null && basis.equals(fingerprint);
    }

    public int units(ResourceLocation form, String fingerprint) {
        return compatible(fingerprint) ? units.getOrDefault(form, 0) : 0;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        if (basis == null || units.isEmpty()) {
            throw new IllegalStateException("Cannot save empty world form units");
        }
        tag.putInt("version", 1);
        tag.putString("basis", basis);
        ListTag list = new ListTag();
        new TreeMap<>(units).forEach((id, amount) -> {
            CompoundTag row = new CompoundTag();
            row.putString("id", id.toString());
            row.putInt("units", amount);
            list.add(row);
        });
        tag.put("forms", list);
        return tag;
    }
}
