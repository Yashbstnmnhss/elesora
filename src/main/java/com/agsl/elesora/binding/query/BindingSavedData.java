package com.agsl.elesora.binding.query;

import net.minecraft.nbt.StringTag;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.rules.VersionInput;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.dimension.DimensionType;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public final class BindingSavedData extends SavedData {
    private static final String NAME = "elesora_bindings";
    private static final int SCHEMA = 31;

    private long seed;
    private long fingerprint;
    private long identityFingerprint;
    private long presentationHash;
    private boolean splitVersion;
    private int schema;
    private int recipes;
    private CompoundTag legacySnapshot;
    private Map<ResourceLocation, BindingIdentity> compositions = Map.of();
    private Map<ResourceLocation, List<ResourceLocation>> parts = Map.of();
    private Map<ResourceLocation, ResourceLocation> roots = Map.of();

    public BindingSavedData() {
    }

    public boolean hasSavedArchive() {
        return legacySnapshot != null || hasSnapshot();
    }

    private BindingSavedData(long seed, long fingerprint, long identityFingerprint, long presentationHash,
            boolean splitVersion, int schema, int recipes,
            Map<ResourceLocation, BindingIdentity> compositions,
            Map<ResourceLocation, List<ResourceLocation>> parts,
            Map<ResourceLocation, ResourceLocation> roots) {
        this.seed = seed;
        this.fingerprint = fingerprint;
        this.identityFingerprint = identityFingerprint;
        this.presentationHash = presentationHash;
        this.splitVersion = splitVersion;
        this.schema = schema;
        this.recipes = recipes;
        this.compositions = compositions;
        this.parts = parts;
        this.roots = roots;
    }

    public static BindingSavedData get(ServerLevel level) {
        var folder = DimensionType.getStorageFolder(level.dimension(),
                level.getServer().getWorldPath(LevelResource.ROOT));
        return get(level.getDataStorage(), folder.resolve("data"));
    }

    public static BindingSavedData get(DimensionDataStorage storage, Path folder) {
        SavedData.Factory<BindingSavedData> factory = new SavedData.Factory<>(() -> {
            var path = folder.resolve(NAME + ".dat");
            if (!Files.notExists(path)) {
                throw new IllegalStateException("Refusing to overwrite unreadable binding snapshot " + path);
            }
            return new BindingSavedData();
        }, BindingSavedData::load, DataFixTypes.LEVEL);
        return storage.computeIfAbsent(factory, NAME);
    }

    public static long combinedFingerprint(ElementTable table, long configSalt, VersionInput input) {
        long hash = 1125899906842597L;
        hash = hash * 31L + table.seed();
        hash = hash * 31L + SCHEMA;
        hash = hash * 31L + input.presentationHash();
        hash = hash * 31L + input.identityHash();
        hash = hash * 31L + configSalt;
        return hash;
    }

    public static long identityFingerprint(long tableSeed, long configSalt, VersionInput input) {
        long hash = 1125899906842597L;
        hash = hash * 31L + tableSeed;
        hash = hash * 31L + SCHEMA;
        hash = hash * 31L + input.identityHash();
        hash = hash * 31L + configSalt;
        return hash;
    }

    public static long identityFingerprint(ElementTable table, long configSalt, VersionInput input) {
        return identityFingerprint(table.seed(), configSalt, input);
    }

    public static long fingerprint(ElementTable table, long configSalt) {
        return fingerprint(table, configSalt, RulesReloadListener.contentHash());
    }

    public static long fingerprint(ElementTable table, long configSalt, long contentHash) {
        return combinedFingerprint(table, configSalt,
                VersionInput.of(contentHash, RecipeGraph.fingerprint()));
    }

    public static long fingerprint(ElementTable table, long configSalt, VersionInput input) {
        return combinedFingerprint(table, configSalt, input);
    }

    public static BindingSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        long seed = tag.getLong("seed");
        long fingerprint = tag.getLong("fingerprint");
        boolean splitVersion = tag.contains("identity_fingerprint", Tag.TAG_LONG)
                && tag.contains("presentation_hash", Tag.TAG_LONG);
        long identityFingerprint = splitVersion ? tag.getLong("identity_fingerprint") : 0L;
        long presentationHash = splitVersion ? tag.getLong("presentation_hash") : 0L;
        int schema = tag.getInt("schema");

        if (schema > SCHEMA) {
            throw new IllegalArgumentException(
                    "Unsupported binding schema: " + schema);
        }
        if (schema == SCHEMA
                && !tag.contains("compositions", Tag.TAG_LIST)) {
            throw new IllegalArgumentException("Missing compositions");
        }

        int recipes = tag.getInt("recipes");
        Map<ResourceLocation, BindingIdentity> compositions = new LinkedHashMap<>();
        ListTag compositionList = tag.getList("compositions", Tag.TAG_COMPOUND);

        if (schema == SCHEMA && compositionList.isEmpty()) {
            throw new IllegalArgumentException("Empty binding archive");
        }

        for (int i = 0; i < compositionList.size(); i++) {
            CompoundTag item = compositionList.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(item.getString("id"));

            if (schema == SCHEMA) {
                if (id == null) {
                    throw new IllegalArgumentException("Invalid binding id");
                }

                var identity = BindingIdentity.CODEC
                        .parse(NbtOps.INSTANCE, item)
                        .getOrThrow();

                if (identity.species().counts().isEmpty()
                        || compositions.putIfAbsent(id, identity) != null) {
                    throw new IllegalArgumentException(
                            "Empty or duplicate binding: " + id);
                }
                continue;
            }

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
                compositions.put(id, new BindingIdentity(
                        new SpeciesIdentity(counts, Optional.empty())));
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

        var loaded = new BindingSavedData(seed, fingerprint,
                identityFingerprint, presentationHash, splitVersion,
                schema, recipes, new TreeMap<>(compositions),
                new TreeMap<>(parts), new TreeMap<>(roots));

        if (schema < SCHEMA) {
            loaded.legacySnapshot = tag.copy();
        }

        return loaded;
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

    public enum Decision {
        KEEP, KEEP_AND_REPORT, USE_NEW, UNRECOVERABLE
    }

    public record VersionDecision(Decision decision, String detail) {
    }

    public VersionDecision decide(long tableSeed, long configSalt, VersionInput input) {
        if (!hasSavedArchive()) {
            return new VersionDecision(Decision.USE_NEW,
                    "no saved snapshot; new world uses the new candidate");
        }
        if (!hasSnapshot()) {
            return new VersionDecision(Decision.UNRECOVERABLE,
                    "saved archive has no compositions");
        }

        long currentIdentity = identityFingerprint(tableSeed, configSalt, input);
        if (!splitVersion) {
            return new VersionDecision(Decision.UNRECOVERABLE,
                    "saved snapshot has no identity/presentation version parameters");
        }
        if (seed != tableSeed || schema != SCHEMA) {
            return new VersionDecision(Decision.UNRECOVERABLE,
                    "saved seed/schema mismatch requires migration before interpretation");
        }
        if (identityFingerprint != currentIdentity) {
            return new VersionDecision(Decision.KEEP_AND_REPORT,
                    "identity constraints changed; keep the saved snapshot and report it");
        }
        if (presentationHash != input.presentationHash()) {
            return new VersionDecision(Decision.KEEP, "presentation-only change; keep the saved binding");
        }
        return new VersionDecision(Decision.KEEP, "version unchanged; keep the saved binding");
    }

    public void apply() {
        if (schema != SCHEMA) {
            throw new IllegalStateException(
                    "Binding snapshot requires explicit migration");
        }

        CompositionStore.clear();
        PartLedger.clear();
        RootHolder.clear();
        CompositionSolver.clear();
        for (var entry : compositions.entrySet()) {
            CompositionStore.putIdentity(
                    entry.getKey(), entry.getValue());

            CompositionSolver.force(entry.getKey(),
                    entry.getValue().species().counts());
        }
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : parts.entrySet()) {
            PartLedger.put(entry.getKey(), entry.getValue());
        }
        RootHolder.set(roots);
    }

    public void capture(long tableSeed, long tableFingerprint) {
        capture(tableSeed, tableFingerprint, 0L, 0L, false);
    }

    public void capture(long tableSeed, long combined, long identity, long presentation) {
        capture(tableSeed, combined, identity, presentation, true);
    }

    private void capture(long tableSeed, long combined, long identity, long presentation, boolean split) {
        seed = tableSeed;
        fingerprint = combined;
        identityFingerprint = identity;
        presentationHash = presentation;
        splitVersion = split;
        schema = SCHEMA;
        recipes = RecipeGraph.outputCount();
        compositions = CompositionStore.allIdentities();
        legacySnapshot = null;
        parts = PartLedger.slotsAll();
        roots = RootHolder.all();
        setDirty();
    }

    public void reset() {
        seed = 0L;
        fingerprint = 0L;
        identityFingerprint = 0L;
        presentationHash = 0L;
        splitVersion = false;
        recipes = 0;
        compositions = Map.of();
        legacySnapshot = null;
        schema = SCHEMA;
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

    public long identityFingerprint() {
        return identityFingerprint;
    }

    public long presentationHash() {
        return presentationHash;
    }

    public boolean splitVersion() {
        return splitVersion;
    }

    public int recipes() {
        return recipes;
    }

    @Override
    public @NotNull CompoundTag save(CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        if (legacySnapshot != null) {
            return tag.merge(legacySnapshot.copy());
        }

        tag.putLong("seed", seed);
        tag.putLong("fingerprint", fingerprint);
        if (splitVersion) {
            tag.putLong("identity_fingerprint", identityFingerprint);
            tag.putLong("presentation_hash", presentationHash);
        }
        tag.putInt("schema", schema);
        tag.putInt("recipes", recipes);
        ListTag compositionList = new ListTag();

        for (var entry : compositions.entrySet()) {
            var encoded = BindingIdentity.CODEC
                    .encodeStart(NbtOps.INSTANCE, entry.getValue())
                    .getOrThrow();

            if (!(encoded instanceof CompoundTag item)) {
                throw new IllegalStateException("Invalid binding encoding");
            }

            item.putString("id", entry.getKey().toString());
            compositionList.add(item);
        }

        tag.put("compositions", compositionList);
        ListTag partList = new ListTag();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : parts.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("id", entry.getKey().toString());
            ListTag slots = new ListTag();
            for (ResourceLocation slot : entry.getValue()) {
                slots.add(StringTag.valueOf(slot.toString()));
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
