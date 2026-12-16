package com.agsl.elesora.container;

import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

public final class ContainerStateSavedData extends SavedData {
    private static final String NAME = "elesora_container_state";
    private static final String SPACES = "spaces";

    private final Map<String, ContentCell> states = new TreeMap<>();

    public static ContainerStateSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ContainerStateSavedData::new, ContainerStateSavedData::load),
                NAME);
    }

    public ContentCell state(String spaceId) {
        ContentCell cell = spaceId == null ? null : states.get(spaceId);
        return cell == null ? ContentCell.EMPTY : cell;
    }

    public void put(String spaceId, ContentCell cell) {
        if (spaceId == null || spaceId.isEmpty()) {
            return;
        }
        if (cell == null || cell.empty()) {
            if (states.remove(spaceId) != null) {
                setDirty();
                ContainerStateHolder.publish(this);
            }
            return;
        }
        states.put(spaceId, cell);
        setDirty();
        ContainerStateHolder.publish(this);
    }

    public void remove(String spaceId) {
        if (spaceId != null && states.remove(spaceId) != null) {
            setDirty();
            ContainerStateHolder.publish(this);
        }
    }

    public Map<String, ContentCell> snapshot() {
        return Collections.unmodifiableMap(new TreeMap<>(states));
    }

    public int size() {
        return states.size();
    }

    public void clear() {
        if (states.isEmpty()) {
            return;
        }
        states.clear();
        setDirty();
        ContainerStateHolder.publish(this);
    }

    public static void clear(ServerLevel level) {
        if (level != null) {
            get(level).clear();
        }
    }

    public int rescan(ServerLevel level) {
        if (level == null) {
            return 0;
        }
        return rescan(id -> {
            BlockPos pos = ContainerSpace.posOf(id);
            return pos != null && ContainerSpace.isContainer(level, pos);
        });
    }

    public int rescan(Predicate<String> valid) {
        int discarded = 0;
        Iterator<Map.Entry<String, ContentCell>> iterator = states.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, ContentCell> entry = iterator.next();
            if (valid != null && valid.test(entry.getKey())) {
                continue;
            }
            iterator.remove();
            discarded++;
            ContainerSpace.warn("container state discarded after failed re-scan: " + entry.getKey());
        }
        if (discarded > 0) {
            setDirty();
            ContainerStateHolder.publish(this);
        }
        return discarded;
    }

    public void publish() {
        ContainerStateHolder.publish(this);
    }

    public static ContainerStateSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ContainerStateSavedData data = new ContainerStateSavedData();
        ListTag list = tag.getList(SPACES, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            String id = entry.getString("id");
            if (!id.isEmpty()) {
                data.states.put(id, ContentField.readCell(entry));
            }
        }
        data.publish();
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag,
                                     HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<String, ContentCell> entry : states.entrySet()) {
            CompoundTag value = ContentField.writeCell(entry.getValue());
            value.putString("id", entry.getKey());
            list.add(value);
        }
        tag.put(SPACES, list);
        return tag;
    }
}
