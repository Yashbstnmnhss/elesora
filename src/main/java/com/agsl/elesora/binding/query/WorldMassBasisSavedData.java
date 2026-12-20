package com.agsl.elesora.binding.query;

import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Files;
import java.util.Optional;

public final class WorldMassBasisSavedData extends SavedData {
    private static final String NAME = "elesora_mass_basis";
    private WorldMassBasis snapshot;

    private WorldMassBasisSavedData() {
    }

    public static WorldMassBasisSavedData get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        var path = level.getServer().getWorldPath(LevelResource.ROOT).resolve("data").resolve(NAME + ".dat");
        Factory<WorldMassBasisSavedData> factory = new Factory<>(() -> {
            if (!Files.notExists(path)) {
                throw new IllegalStateException("Refusing to overwrite unreadable mass basis " + path);
            }
            return new WorldMassBasisSavedData();
        }, WorldMassBasisSavedData::load, DataFixTypes.LEVEL);
        return overworld.getDataStorage().computeIfAbsent(factory, NAME);
    }

    private static WorldMassBasisSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains("snapshot", Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("Missing mass basis snapshot");
        }
        WorldMassBasisSavedData data = new WorldMassBasisSavedData();
        data.snapshot = WorldMassBasis.load(tag.getCompound("snapshot"));
        return data;
    }

    public Optional<WorldMassBasis> compatible(ElementTable table) {
        return snapshot != null && snapshot.compatible(table) ? Optional.of(snapshot) : Optional.empty();
    }

    public boolean present() {
        return snapshot != null;
    }

    public boolean install(WorldMassBasis candidate, ElementTable table) {
        if (snapshot != null || candidate == null || !candidate.compatible(table)) {
            return false;
        }
        snapshot = candidate;
        setDirty();
        return true;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        if (snapshot == null) {
            throw new IllegalStateException("Cannot save an empty mass basis");
        }
        tag.put("snapshot", snapshot.save());
        return tag;
    }
}
