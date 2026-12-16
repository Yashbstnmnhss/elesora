package com.agsl.elesora.discovery;

import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class DiscoverySavedData extends SavedData {
    private static final String NAME = "elesora_discoveries";
    private static final int SCHEMA = 1;

    private final DiscoveryLedger ledger = new DiscoveryLedger(0L);

    DiscoverySavedData() {
    }

    public static DiscoverySavedData get(ServerLevel level) {
        SavedData.Factory<DiscoverySavedData> factory = new SavedData.Factory<>(
                DiscoverySavedData::new, DiscoverySavedData::load, DataFixTypes.LEVEL);
        return level.getDataStorage().computeIfAbsent(factory, NAME);
    }

    static DiscoverySavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        DiscoverySavedData data = new DiscoverySavedData();
        data.ledger.adoptVersion(tag.getLong("version"));
        ListTag entries = tag.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            CompoundIdentity identity = identityFromTag(entry.getCompound("id"));
            List<MotifLabel> labels = new ArrayList<>();
            ListTag labelList = entry.getList("labels", Tag.TAG_COMPOUND);
            for (int j = 0; j < labelList.size(); j++) {
                CompoundTag one = labelList.getCompound(j);
                labels.add(new MotifLabel(one.getString("id"), one.getString("kind")));
            }
            data.ledger.record(identity, new Identification(labels));
        }
        return data;
    }

    public void adoptVersion(long versionHash) {
        ledger.adoptVersion(versionHash);
        setDirty();
    }

    public void record(Observation observation, Identification identification) {
        ledger.record(observation.identity(), identification);
        setDirty();
    }

    public DiscoveryLedger ledger() {
        return ledger;
    }

    public long versionHash() {
        return ledger.versionHash();
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        tag.putInt("schema", SCHEMA);
        tag.putLong("version", ledger.versionHash());
        ListTag entries = new ListTag();
        for (Map.Entry<CompoundIdentity, Identification> entry : ledger.entries().entrySet()) {
            CompoundTag item = new CompoundTag();
            item.put("id", identityToTag(entry.getKey()));
            ListTag labels = new ListTag();
            for (MotifLabel label : entry.getValue().labels()) {
                CompoundTag one = new CompoundTag();
                one.putString("id", label.id());
                one.putString("kind", label.kind());
                labels.add(one);
            }
            item.put("labels", labels);
            entries.add(item);
        }
        tag.put("entries", entries);
        return tag;
    }

    private static CompoundTag identityToTag(CompoundIdentity identity) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("hash", identity.structureHash());
        ListTag counts = new ListTag();
        for (ElementCount count : identity.composition()) {
            CompoundTag one = new CompoundTag();
            one.putInt("element", count.elementIndex());
            one.putInt("variant", count.variantId());
            one.putInt("count", count.count());
            counts.add(one);
        }
        tag.put("counts", counts);
        return tag;
    }

    private static CompoundIdentity identityFromTag(CompoundTag tag) {
        List<ElementCount> counts = new ArrayList<>();
        ListTag list = tag.getList("counts", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag one = list.getCompound(i);
            counts.add(new ElementCount(one.getInt("element"), one.getInt("variant"), one.getInt("count")));
        }
        return new CompoundIdentity(counts, tag.getLong("hash"));
    }
}
