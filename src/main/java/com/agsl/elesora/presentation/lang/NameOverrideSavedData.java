package com.agsl.elesora.presentation.lang;

import com.agsl.elesora.Elesora;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jetbrains.annotations.NotNull;

public final class NameOverrideSavedData extends SavedData {
    private static final String NAME = "elesora_name_overrides";

    private NameOverrides state;

    private NameOverrideSavedData(NameOverrides state) {
        this.state = state;
    }

    public static NameOverrideSavedData getOrCreate(ServerLevel level, long version) {
        SavedData.Factory<NameOverrideSavedData> factory = new SavedData.Factory<>(
                () -> new NameOverrideSavedData(NameOverrides.EMPTY.withVersion(version)),
                (tag, provider) -> {
                    NameOverrides loaded = NameOverrides.CODEC.parse(NbtOps.INSTANCE, tag.get("state"))
                            .result().orElseGet(() -> NameOverrides.EMPTY.withVersion(version));
                    if (loaded.mismatch(version)) {
                        Elesora.LOGGER.warn("name overrides version mismatch: stored={} current={} (kept)",
                                loaded.version(), version);
                    }
                    return new NameOverrideSavedData(loaded);
                },
                DataFixTypes.LEVEL
        );
        DimensionDataStorage storage = level.getDataStorage();
        return storage.computeIfAbsent(factory, NAME);
    }

    public NameOverrides state() {
        return state;
    }

    public String name(String key) {
        return state.name(key);
    }

    public void set(String key, String name) {
        state = state.put(key, name);
        setDirty();
    }

    public void clear(String key) {
        state = state.remove(key);
        setDirty();
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        NameOverrides.CODEC.encodeStart(NbtOps.INSTANCE, state).result()
                .ifPresent(value -> tag.put("state", value));
        return tag;
    }
}
