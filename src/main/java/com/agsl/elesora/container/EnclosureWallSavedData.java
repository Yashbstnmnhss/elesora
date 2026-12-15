package com.agsl.elesora.container;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.TreeMap;

public final class EnclosureWallSavedData extends SavedData {
    private static final String NAME = "elesora_enclosure_walls";
    private static final String STATES = "states";

    public record WallState(double heatCapacity, double temperature) {
    }

    private final Map<String, WallState> states = new TreeMap<>();

    public static EnclosureWallSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(EnclosureWallSavedData::new, EnclosureWallSavedData::load),
                NAME);
    }

    public WallState state(Enclosure enclosure, double heatCapacity, double defaultTemperature) {
        return state(enclosure.geometryKey(), heatCapacity, defaultTemperature);
    }

    public WallState state(String id, double heatCapacity, double defaultTemperature) {
        double capacity = Math.max(0.0, heatCapacity);
        WallState existing = states.get(id);
        if (existing == null) {
            WallState created = new WallState(capacity, defaultTemperature);
            states.put(id, created);
            setDirty();
            return created;
        }
        if (Math.abs(existing.heatCapacity() - capacity) > 1.0e-9) {
            WallState repaired = new WallState(capacity, existing.temperature());
            states.put(id, repaired);
            setDirty();
            return repaired;
        }
        return existing;
    }

    public void setTemperature(Enclosure enclosure, double heatCapacity, double temperature) {
        setTemperature(enclosure.geometryKey(), heatCapacity, temperature);
    }

    public void setTemperature(String id, double heatCapacity, double temperature) {
        WallState next = new WallState(Math.max(0.0, heatCapacity), temperature);
        if (!next.equals(states.get(id))) {
            states.put(id, next);
            setDirty();
        }
    }

    public void clear() {
        if (!states.isEmpty()) {
            states.clear();
            setDirty();
        }
    }

    public static void clear(ServerLevel level) {
        if (level != null) {
            get(level).clear();
        }
    }

    public static EnclosureWallSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        EnclosureWallSavedData data = new EnclosureWallSavedData();
        ListTag list = tag.getList(STATES, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            data.states.put(entry.getString("id"),
                    new WallState(entry.getDouble("capacity"), entry.getDouble("temperature")));
        }
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag,
                                     HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<String, WallState> entry : states.entrySet()) {
            CompoundTag value = new CompoundTag();
            value.putString("id", entry.getKey());
            value.putDouble("capacity", entry.getValue().heatCapacity());
            value.putDouble("temperature", entry.getValue().temperature());
            list.add(value);
        }
        tag.put(STATES, list);
        return tag;
    }
}
