package com.agsl.elesora.binding.query;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class BindingSavedData extends SavedData {
    private static final String NAME = "elesora_bindings";
    private static final int SCHEMA = 30;

    private long seed;
    private long fingerprint;
    private int schema;
    private int recipes;
    private Map<ResourceLocation, List<ElementCount>> compositions = Map.of();
    private Map<ResourceLocation, List<ResourceLocation>> parts = Map.of();
    private Map<ResourceLocation, ResourceLocation> roots = Map.of();

    BindingSavedData() {
    }

    private BindingSavedData(long seed, long fingerprint, int schema, int recipes,
                             Map<ResourceLocation, List<ElementCount>> compositions,
                             Map<ResourceLocation, List<ResourceLocation>> parts,
                             Map<ResourceLocation, ResourceLocation> roots) {
        this.seed = seed;
        this.fingerprint = fingerprint;
        this.schema = schema;
        this.recipes = recipes;
        this.compositions = compositions;
        this.parts = parts;
        this.roots = roots;
    }

    public static BindingSavedData get(ServerLevel level) {
        SavedData.Factory<BindingSavedData> factory = new SavedData.Factory<>(
                BindingSavedData::new, BindingSavedData::load, DataFixTypes.LEVEL);
        DimensionDataStorage storage = level.getDataStorage();
        return storage.computeIfAbsent(factory, NAME);
    }

    public static long fingerprint(ElementTable table, long configSalt) {
        long hash = 1125899906842597L;
        hash = hash * 31L + table.seed();
        hash = hash * 31L + SCHEMA;
        hash = hash * 31L + com.agsl.elesora.rules.RulesReloadListener.contentHash();
        hash = hash * 31L + RecipeGraph.fingerprint();
        hash = hash * 31L + configSalt;
        return hash;
    }

    static BindingSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        long seed = tag.getLong("seed");
        long fingerprint = tag.getLong("fingerprint");
        int schema = tag.getInt("schema");
        int recipes = tag.getInt("recipes");
        Map<ResourceLocation, List<ElementCount>> compositions = new LinkedHashMap<>();
        ListTag compositionList = tag.getList("compositions", Tag.TAG_COMPOUND);
        for (int i = 0; i < compositionList.size(); i++) {
            CompoundTag item = compositionList.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(item.getString("id"));
            if (id == null) {
                Elesora.LOGGER.warn("binding snapshot: skipping bad composition id '{}'",
                        item.getString("id"));
                continue;
            }
            List<ElementCount> counts = new ArrayList<>();
            ListTag countList = item.getList("counts", Tag.TAG_COMPOUND);
            for (int j = 0; j < countList.size(); j++) {
                CompoundTag one = countList.getCompound(j);
                if (one.contains("variant") && (!one.contains("variant", Tag.TAG_INT)
                        || one.getInt("variant") < 0)) {
                    throw new IllegalArgumentException("Invalid binding variant for " + id);
                }
                int variant = one.contains("variant") ? one.getInt("variant") : ElementCount.MAIN_VARIANT;
                counts.add(new ElementCount(one.getInt("element"), variant, one.getInt("count")));
            }
            if (!counts.isEmpty()) {
                compositions.put(id, List.copyOf(counts));
            } else {
                Elesora.LOGGER.warn("binding snapshot: empty composition for {}", id);
            }
        }
        Map<ResourceLocation, List<ResourceLocation>> parts = new LinkedHashMap<>();
        ListTag partList = tag.getList("parts", Tag.TAG_COMPOUND);
        for (int i = 0; i < partList.size(); i++) {
            CompoundTag item = partList.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(item.getString("id"));
            if (id == null) {
                Elesora.LOGGER.warn("binding snapshot: skipping bad parts id '{}'",
                        item.getString("id"));
                continue;
            }
            List<ResourceLocation> slots = new ArrayList<>();
            ListTag slotList = item.getList("slots", Tag.TAG_STRING);
            for (int j = 0; j < slotList.size(); j++) {
                ResourceLocation slot = ResourceLocation.tryParse(slotList.getString(j));
                if (slot != null) {
                    slots.add(slot);
                } else {
                    Elesora.LOGGER.warn("binding snapshot: bad part slot '{}' for {}",
                            slotList.getString(j), id);
                }
            }
            if (!slots.isEmpty()) {
                parts.put(id, List.copyOf(slots));
            } else {
                Elesora.LOGGER.warn("binding snapshot: empty parts for {}", id);
            }
        }
        Map<ResourceLocation, ResourceLocation> roots = new LinkedHashMap<>();
        ListTag rootList = tag.getList("roots", Tag.TAG_COMPOUND);
        for (int i = 0; i < rootList.size(); i++) {
            CompoundTag item = rootList.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(item.getString("id"));
            ResourceLocation root = ResourceLocation.tryParse(item.getString("root"));
            if (id != null && root != null) {
                roots.put(id, root);
            }
        }
        return new BindingSavedData(seed, fingerprint, schema, recipes,
                new TreeMap<>(compositions), new TreeMap<>(parts), new TreeMap<>(roots));
    }

    public boolean seedMatches(long tableSeed) {
        return schema == SCHEMA && seed == tableSeed && !compositions.isEmpty();
    }

    public boolean matches(long tableSeed, long tableFingerprint) {
        return schema == SCHEMA && seed == tableSeed && fingerprint == tableFingerprint
                && !compositions.isEmpty();
    }

    public boolean stale(long tableSeed, long tableFingerprint) {
        return !compositions.isEmpty()
                && (seed != tableSeed || fingerprint != tableFingerprint || schema != SCHEMA);
    }

    public void apply() {
        CompositionStore.clear();
        PartLedger.clear();
        RootHolder.clear();
        CompositionSolver.clear();
        for (Map.Entry<ResourceLocation, List<ElementCount>> entry : compositions.entrySet()) {
            CompositionStore.put(entry.getKey(), entry.getValue());
            CompositionSolver.force(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : parts.entrySet()) {
            PartLedger.put(entry.getKey(), entry.getValue());
        }
        RootHolder.set(roots);
    }

    public void capture(long tableSeed, long tableFingerprint) {
        seed = tableSeed;
        fingerprint = tableFingerprint;
        schema = SCHEMA;
        recipes = RecipeGraph.outputCount();
        compositions = CompositionStore.all();
        parts = PartLedger.slotsAll();
        roots = RootHolder.all();
        setDirty();
    }

    public void reset() {
        seed = 0L;
        fingerprint = 0L;
        recipes = 0;
        compositions = Map.of();
        parts = Map.of();
        roots = Map.of();
        CompositionStore.clear();
        PartLedger.clear();
        RootHolder.clear();
        CompositionSolver.clear();
        setDirty();
    }

    public int compositions() {
        return compositions.size();
    }

    public int parts() {
        return parts.size();
    }

    public int roots() {
        return roots.size();
    }

    public boolean hasSnapshot() {
        return !compositions.isEmpty();
    }

    public long seed() {
        return seed;
    }

    public int schema() {
        return schema;
    }

    public List<ResourceLocation> ids() {
        return List.copyOf(compositions.keySet());
    }

    public long fingerprint() {
        return fingerprint;
    }

    public int recipes() {
        return recipes;
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        tag.putLong("seed", seed);
        tag.putLong("fingerprint", fingerprint);
        tag.putInt("schema", schema);
        tag.putInt("recipes", recipes);
        ListTag compositionList = new ListTag();
        for (Map.Entry<ResourceLocation, List<ElementCount>> entry : compositions.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("id", entry.getKey().toString());
            ListTag counts = new ListTag();
            for (ElementCount count : entry.getValue()) {
                CompoundTag one = new CompoundTag();
                one.putInt("element", count.elementIndex());
                if (count.variantId() < 0) {
                    throw new IllegalArgumentException("Invalid binding variant for " + entry.getKey());
                }
                if (!count.mainVariant()) {
                    one.putInt("variant", count.variantId());
                }
                one.putInt("count", count.count());
                counts.add(one);
            }
            item.put("counts", counts);
            compositionList.add(item);
        }
        tag.put("compositions", compositionList);
        ListTag partList = new ListTag();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : parts.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("id", entry.getKey().toString());
            ListTag slots = new ListTag();
            for (ResourceLocation slot : entry.getValue()) {
                slots.add(net.minecraft.nbt.StringTag.valueOf(slot.toString()));
            }
            item.put("slots", slots);
            partList.add(item);
        }
        tag.put("parts", partList);
        ListTag rootList = new ListTag();
        for (Map.Entry<ResourceLocation, ResourceLocation> entry : roots.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("id", entry.getKey().toString());
            item.putString("root", entry.getValue().toString());
            rootList.add(item);
        }
        tag.put("roots", rootList);
        return tag;
    }
}
