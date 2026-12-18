package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.rules.VersionInput;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.neoforge.common.IOUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class R05OuterValidationTest {
    private static final String NAME = "elesora_bindings";
    private static final long SEED = 4242L;
    private static final long SALT = 7L;
    private static final ElementTable TABLE = new ElementTable(SEED, List.of());
    private static final ResourceLocation TARGET =
            ResourceLocation.fromNamespaceAndPath("elesora", "r05_outer_validation");
    private static final Path OUT = Path.of("build/h1-task3");

    private static final DataFixer NOOP_FIXER = new DataFixer() {
        @Override
        public <T> Dynamic<T> update(DSL.TypeReference type, Dynamic<T> data, int from, int to) {
            return data;
        }

        @Override
        public Schema getSchema(int version) {
            return null;
        }
    };

    @TempDir
    Path temp;

    private Map<ResourceLocation, List<ElementCount>> compositionsBefore;
    private Map<ResourceLocation, List<ResourceLocation>> partsBefore;
    private Map<ResourceLocation, ResourceLocation> rootsBefore;

    @BeforeAll
    static void bootstrap() throws IOException {
        SharedConstants.tryDetectVersion();
        Files.createDirectories(OUT);
    }

    @BeforeEach
    void snapshot() {
        compositionsBefore = CompositionStore.all();
        partsBefore = PartLedger.slotsAll();
        rootsBefore = RootHolder.all();
    }

    @AfterEach
    void restore() {
        CompositionStore.clear();
        compositionsBefore.forEach(CompositionStore::put);
        PartLedger.clear();
        partsBefore.forEach(PartLedger::put);
        RootHolder.set(rootsBefore);
    }

    private record Count(int element, int count, Integer variant) {
    }

    private static CompoundTag composition(String id, Count... counts) {
        CompoundTag item = new CompoundTag();
        item.putString("id", id);
        ListTag list = new ListTag();
        for (Count c : counts) {
            CompoundTag one = new CompoundTag();
            one.putInt("element", c.element());
            one.putInt("count", c.count());
            if (c.variant() != null) {
                one.putInt("variant", c.variant());
            }
            list.add(one);
        }
        item.put("counts", list);
        return item;
    }

    private static CompoundTag baseTag(long seed, long fingerprint, int schema, int recipes) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("seed", seed);
        tag.putLong("fingerprint", fingerprint);
        tag.putInt("schema", schema);
        tag.putInt("recipes", recipes);
        return tag;
    }

    private static void addPartsAndRoots(CompoundTag tag) {
        ListTag parts = new ListTag();
        CompoundTag part = new CompoundTag();
        part.putString("id", TARGET.toString());
        ListTag slots = new ListTag();
        slots.add(net.minecraft.nbt.StringTag.valueOf("minecraft:stick"));
        part.put("slots", slots);
        parts.add(part);
        tag.put("parts", parts);
        ListTag roots = new ListTag();
        CompoundTag root = new CompoundTag();
        root.putString("id", TARGET.toString());
        root.put("root", net.minecraft.nbt.StringTag.valueOf("minecraft:iron_ingot"));
        roots.add(root);
        tag.put("roots", roots);
    }

    private static void addSplitVersion(CompoundTag tag, VersionInput input) {
        tag.putLong("identity_fingerprint", BindingSavedData.identityFingerprint(TABLE, SALT, input));
        tag.putLong("presentation_hash", input.presentationHash());
    }

    private static long currentFingerprint() {
        return BindingSavedData.fingerprint(TABLE, SALT);
    }

    private static void writeDat(Path dir, CompoundTag data) throws IOException {
        CompoundTag root = new CompoundTag();
        root.put("data", data);
        NbtUtils.addCurrentDataVersion(root);
        NbtIo.writeCompressed(root, dir.resolve(NAME + ".dat"));
    }

    private static CompoundTag readData(Path dir) throws IOException {
        CompoundTag root = NbtIo.readCompressed(
                dir.resolve(NAME + ".dat"), NbtAccounter.unlimitedHeap());
        assertNotNull(root, "saved dat must be readable");
        return root.getCompound("data");
    }

    private static byte[] raw(Path dir) throws IOException {
        return Files.readAllBytes(dir.resolve(NAME + ".dat"));
    }

    private static String hash(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                sb.append(String.format("%02x", digest[i]));
            }
            return bytes.length + "B@" + sb;
        } catch (Exception error) {
            return bytes.length + "B";
        }
    }

    private static DimensionDataStorage storage(Path dir) {
        return new DimensionDataStorage(dir.toFile(), NOOP_FIXER, null);
    }

    private static BindingSavedData loadViaStorage(DimensionDataStorage storage) {
        return storage.computeIfAbsent(new SavedData.Factory<>(
                BindingSavedData::new, BindingSavedData::load, DataFixTypes.LEVEL), NAME);
    }

    private static boolean runInit(BindingSavedData bindings, DimensionDataStorage storage,
                                   Path dir, List<String> trace) {
        long fingerprint = currentFingerprint();
        boolean seedMatches = bindings.seedMatches(TABLE.seed());
        boolean matches = bindings.matches(TABLE.seed(), fingerprint);
        boolean stale = seedMatches && !matches;
        boolean snapshotLoaded = seedMatches && !stale;
        trace.add("fingerprint(current)=" + fingerprint);
        trace.add("seedMatches=" + seedMatches);
        trace.add("matches=" + matches);
        trace.add("snapshotStale=" + stale);
        trace.add("snapshotLoaded=" + snapshotLoaded);
        trace.add("hasSnapshot(before)=" + bindings.hasSnapshot());
        String action;
        if (seedMatches) {
            if (stale) {
                bindings.reset();
                trace.add("reset() called");
                action = "reset+rebuild";
            } else {
                bindings.apply();
                trace.add("apply() called");
                action = "apply";
            }
        } else {
            action = bindings.hasSnapshot() ? "rebuild(incompatible snapshot)" : "rebuild(no snapshot)";
        }
        trace.add("action=" + action);
        if (!snapshotLoaded) {
            CompositionStore.put(TARGET, List.of(new ElementCount(3, 0, 2)));
            bindings.capture(TABLE.seed(), fingerprint);
            trace.add("capture() called");
            storage.save();
            IOUtilities.waitUntilIOWorkerComplete();
            trace.add("storage.save() called");
        }
        return !snapshotLoaded;
    }

    private static void record(String name, List<String> trace) throws IOException {
        Files.writeString(OUT.resolve(name + ".txt"), String.join("\n", trace) + "\n");
    }

    private static int variantOf(CompoundTag data, String id) {
        for (int i = 0; i < data.getList("compositions", Tag.TAG_COMPOUND).size(); i++) {
            CompoundTag item = data.getList("compositions", Tag.TAG_COMPOUND).getCompound(i);
            if (id.equals(item.getString("id"))) {
                return item.getList("counts", Tag.TAG_COMPOUND).getCompound(0).getInt("variant");
            }
        }
        throw new AssertionError("missing composition " + id);
    }

    @Test
    void schema30WithoutVariantAppliesAndKeepsFile() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_a"));
        long fingerprint = currentFingerprint();
        VersionInput input = VersionInput.of(
                RulesReloadListener.contentHash(), RecipeGraph.fingerprint());
        CompoundTag data = baseTag(SEED, fingerprint, 30, 1);
        addSplitVersion(data, input);
        ListTag comps = new ListTag();
        comps.add(composition(TARGET.toString(), new Count(3, 2, null), new Count(7, 1, null)));
        data.put("compositions", comps);
        addPartsAndRoots(data);
        writeDat(dir, data);

        List<String> trace = new ArrayList<>();
        trace.add("case=A schema30-no-variant");
        byte[] before = raw(dir);
        trace.add("file(before)=" + hash(before));
        DimensionDataStorage storage = storage(dir);
        BindingSavedData bindings = loadViaStorage(storage);
        trace.add("loaded schema=" + bindings.schema() + " seed=" + bindings.seed()
                + " fingerprint=" + bindings.fingerprint() + " compositions=" + bindings.compositions());
        trace.add("variant(read)=" + variantOf(readData(dir), TARGET.toString()));

        assertTrue(bindings.seedMatches(TABLE.seed()));
        assertTrue(bindings.matches(TABLE.seed(), fingerprint));
        assertTrue(bindings.hasSnapshot());
        assertEquals(0, variantOf(readData(dir), TARGET.toString()));
        boolean rebuilt = runInit(bindings, storage, dir, trace);
        assertFalse(rebuilt);
        trace.add("file(after)=" + hash(raw(dir)));
        assertTrue(java.util.Arrays.equals(before, raw(dir)), "compatible file must not change");
        record("case-a-schema30-no-variant", trace);
    }

    @Test
    void explicitNonMainVariantAppliesAndKeepsFile() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_b"));
        long fingerprint = currentFingerprint();
        VersionInput input = VersionInput.of(
                RulesReloadListener.contentHash(), RecipeGraph.fingerprint());
        CompoundTag data = baseTag(SEED, fingerprint, 30, 1);
        addSplitVersion(data, input);
        ListTag comps = new ListTag();
        comps.add(composition(TARGET.toString(),
                new Count(3, 2, null), new Count(3, 2, 1)));
        data.put("compositions", comps);
        addPartsAndRoots(data);
        writeDat(dir, data);

        List<String> trace = new ArrayList<>();
        trace.add("case=B explicit-non-main-variant");
        trace.add("file(before)=" + hash(raw(dir)));
        byte[] before = raw(dir);
        DimensionDataStorage storage = storage(dir);
        BindingSavedData bindings = loadViaStorage(storage);
        trace.add("loaded schema=" + bindings.schema() + " seed=" + bindings.seed()
                + " compositions=" + bindings.compositions());
        assertTrue(bindings.seedMatches(TABLE.seed()));
        assertTrue(bindings.matches(TABLE.seed(), fingerprint));
        CompoundTag stored = readData(dir).getList("compositions", Tag.TAG_COMPOUND).getCompound(0)
                .getList("counts", Tag.TAG_COMPOUND).getCompound(1);
        trace.add("explicit variant in file=" + stored.getInt("variant"));
        assertEquals(1, stored.getInt("variant"));

        boolean rebuilt = runInit(bindings, storage, dir, trace);
        assertFalse(rebuilt);
        trace.add("file(after)=" + hash(raw(dir)));
        assertTrue(java.util.Arrays.equals(before, raw(dir)), "valid file must not change");
        record("case-b-explicit-variant", trace);
    }

    @Test
    void schema29IsParsedButRebuiltByInitialization() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_c"));
        long fingerprint = currentFingerprint();
        CompoundTag data = baseTag(SEED, fingerprint, 29, 4);
        ListTag comps = new ListTag();
        comps.add(composition(TARGET.toString(), new Count(5, 3, null)));
        data.put("compositions", comps);
        addPartsAndRoots(data);
        writeDat(dir, data);

        List<String> trace = new ArrayList<>();
        trace.add("case=C schema29");
        byte[] before = raw(dir);
        trace.add("file(before)=" + hash(before));
        DimensionDataStorage storage = storage(dir);
        BindingSavedData bindings = loadViaStorage(storage);
        trace.add("loaded schema=" + bindings.schema() + " seed=" + bindings.seed()
                + " compositions=" + bindings.compositions()
                + " splitVersion=" + bindings.splitVersion());
        assertEquals(29, bindings.schema());
        assertTrue(bindings.hasSnapshot());
        assertFalse(bindings.seedMatches(TABLE.seed()));
        assertFalse(bindings.matches(TABLE.seed(), fingerprint));

        boolean rebuilt = runInit(bindings, storage, dir, trace);
        assertTrue(rebuilt);
        trace.add("file(after)=" + hash(raw(dir)));
        assertFalse(java.util.Arrays.equals(before, raw(dir)), "schema29 file must be rebuilt");
        CompoundTag after = readData(dir);
        trace.add("rebuilt schema=" + after.getInt("schema") + " seed=" + after.getLong("seed")
                + " fingerprint=" + after.getLong("fingerprint"));
        assertEquals(30, after.getInt("schema"));
        assertEquals(SEED, after.getLong("seed"));
        record("case-c-schema29", trace);
    }

    @Test
    void badVariantIsRejectedByParserButSilentlySwallowedByStorage() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_d"));
        long fingerprint = currentFingerprint();
        CompoundTag data = baseTag(SEED, fingerprint, 30, 1);
        ListTag comps = new ListTag();
        comps.add(composition(TARGET.toString(), new Count(3, 2, -1)));
        data.put("compositions", comps);
        addPartsAndRoots(data);

        List<String> trace = new ArrayList<>();
        trace.add("case=D bad-field variant=-1");
        assertThrows(IllegalArgumentException.class, () -> BindingSavedData.load(data, null));
        var guarded = Files.createDirectories(temp.resolve("guarded"));
        writeDat(guarded, data);
        var original = raw(guarded);
        var guardedStorage = storage(guarded);
        assertThrows(IllegalStateException.class, () -> BindingSavedData.get(guardedStorage, guarded));
        guardedStorage.save();
        assertArrayEquals(original, raw(guarded));
        trace.add("BindingSavedData.load(bad tag) -> IllegalArgumentException (parser rejects)");
        writeDat(dir, data);
        byte[] before = raw(dir);
        trace.add("file(before)=" + hash(before));

        DimensionDataStorage storage = storage(dir);
        BindingSavedData bindings = loadViaStorage(storage);
        trace.add("loaded after computeIfAbsent: seed=" + bindings.seed()
                + " schema=" + bindings.schema() + " compositions=" + bindings.compositions()
                + " hasSnapshot=" + bindings.hasSnapshot());
        assertFalse(bindings.hasSnapshot(), "swallowed load returns a fresh empty data object");
        assertEquals(0L, bindings.seed());
        assertFalse(bindings.seedMatches(TABLE.seed()));

        boolean rebuilt = runInit(bindings, storage, dir, trace);
        assertTrue(rebuilt, "fresh empty data triggers capture+save, overwriting the bad file");
        trace.add("file(after)=" + hash(raw(dir)));
        assertFalse(java.util.Arrays.equals(before, raw(dir)), "bad file must be overwritten");
        CompoundTag after = readData(dir);
        trace.add("rebuilt schema=" + after.getInt("schema") + " seed=" + after.getLong("seed")
                + " compositions=" + after.getList("compositions", Tag.TAG_COMPOUND).size());
        assertEquals(30, after.getInt("schema"));
        assertEquals(SEED, after.getLong("seed"));
        trace.add("DEFECT: bad snapshot silently swallowed, no error reached the caller, file rebuilt");
        record("case-d-bad-field", trace);
    }

    @Test
    void staleFingerprintResetsAndRebuilds() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_e"));
        long current = currentFingerprint();
        long stale = current + 1L;
        VersionInput input = VersionInput.of(
                RulesReloadListener.contentHash(), RecipeGraph.fingerprint());
        CompoundTag data = baseTag(SEED, stale, 30, 1);
        addSplitVersion(data, input);
        ListTag comps = new ListTag();
        comps.add(composition(TARGET.toString(), new Count(3, 2, null)));
        data.put("compositions", comps);
        addPartsAndRoots(data);
        writeDat(dir, data);

        List<String> trace = new ArrayList<>();
        trace.add("case=E stale-fingerprint saved=" + stale + " current=" + current);
        byte[] before = raw(dir);
        trace.add("file(before)=" + hash(before));
        DimensionDataStorage storage = storage(dir);
        BindingSavedData bindings = loadViaStorage(storage);
        trace.add("loaded fingerprint=" + bindings.fingerprint());
        assertEquals(stale, bindings.fingerprint());
        assertTrue(bindings.seedMatches(TABLE.seed()));
        assertFalse(bindings.matches(TABLE.seed(), current));

        boolean rebuilt = runInit(bindings, storage, dir, trace);
        assertTrue(rebuilt);
        trace.add("file(after)=" + hash(raw(dir)));
        assertFalse(java.util.Arrays.equals(before, raw(dir)));
        CompoundTag after = readData(dir);
        trace.add("rebuilt fingerprint=" + after.getLong("fingerprint"));
        assertEquals(current, after.getLong("fingerprint"));
        record("case-e-stale-fingerprint", trace);
    }

    private record Attempt(String decision, boolean overwritten, String exception,
                           byte[] before, byte[] after) {
    }

    private static Path dat(Path dir) {
        return dir.resolve(NAME + ".dat");
    }

    private static byte[] rawOrMissing(Path dir) throws IOException {
        Path file = dat(dir);
        return Files.exists(file) ? Files.readAllBytes(file) : null;
    }

    private static String hashOrMissing(byte[] bytes) {
        return bytes == null ? "missing" : hash(bytes);
    }

    private static CompoundTag badSaveData(long fingerprint) {
        CompoundTag data = baseTag(SEED, fingerprint, 30, 1);
        ListTag comps = new ListTag();
        comps.add(composition(TARGET.toString(), new Count(3, 2, -1)));
        data.put("compositions", comps);
        addPartsAndRoots(data);
        return data;
    }

    private static Attempt loadAndInit(Path dir, List<String> trace) throws IOException {
        byte[] before = rawOrMissing(dir);
        trace.add("file(before)=" + hashOrMissing(before));
        DimensionDataStorage storage = storage(dir);
        String decision = "REFUSED";
        String exception = null;
        BindingSavedData bindings = null;
        try {
            bindings = BindingSavedData.get(storage, dir);
        } catch (Throwable error) {
            exception = error.getClass().getName() + ": " + error.getMessage();
            trace.add("BindingSavedData.get threw " + exception);
        }
        if (bindings != null) {
            long fingerprint = currentFingerprint();
            BindingSavedData.VersionDecision versionDecision = bindings.decide(
                    TABLE.seed(), SALT, VersionInput.of(
                            RulesReloadListener.contentHash(), RecipeGraph.fingerprint()));
            decision = versionDecision.decision().name();
            trace.add("fingerprint(current)=" + fingerprint);
            trace.add("decision=" + versionDecision.decision() + " detail=" + versionDecision.detail());
            trace.add("loaded seed=" + bindings.seed() + " schema=" + bindings.schema()
                    + " compositions=" + bindings.compositions()
                    + " hasSnapshot=" + bindings.hasSnapshot()
                    + " seedMatches=" + bindings.seedMatches(TABLE.seed())
                    + " matches=" + bindings.matches(TABLE.seed(), fingerprint));
            try {
                boolean rebuilt = runInit(bindings, storage, dir, trace);
                trace.add("rebuilt=" + rebuilt);
            } catch (Throwable error) {
                exception = error.getClass().getName() + ": " + error.getMessage();
                trace.add("init exception=" + exception);
            }
            try {
                IOUtilities.waitUntilIOWorkerComplete();
            } catch (Throwable error) {
                String wait = error.getClass().getName() + ": " + error.getMessage();
                trace.add("io wait exception=" + wait);
                if (exception == null) {
                    exception = wait;
                }
            }
        }
        byte[] after = rawOrMissing(dir);
        trace.add("file(after)=" + hashOrMissing(after));
        boolean overwritten = before != null
                && (after == null || !java.util.Arrays.equals(before, after));
        trace.add("overwritten=" + overwritten);
        return new Attempt(decision, overwritten, exception, before, after);
    }

    @Test
    void truncatedDatIsNotRebuiltOver() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_f"));
        writeDat(dir, badSaveData(currentFingerprint()));
        byte[] full = raw(dir);
        Files.write(dat(dir), java.util.Arrays.copyOf(full, full.length / 2));
        List<String> trace = new ArrayList<>();
        trace.add("case=F truncated-dat original=" + hash(full));
        assertThrows(Exception.class, () -> NbtIo.readCompressed(
                dat(dir), NbtAccounter.unlimitedHeap()));
        trace.add("NbtIo.readCompressed(truncated) -> throws");
        Attempt attempt = loadAndInit(dir, trace);
        trace.add("DEFECT if overwritten: truncated bad file replaced by rebuilt snapshot");
        record("case-f-truncated", trace);
        assertFalse(attempt.overwritten(),
                "truncated bad save must not be rebuilt over; decision=" + attempt.decision());
    }

    @Test
    void readOnlyBadFileIsNotRebuiltOver() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_g"));
        writeDat(dir, badSaveData(currentFingerprint()));
        Path file = dat(dir);
        java.io.File fileHandle = file.toFile();
        List<String> trace = new ArrayList<>();
        trace.add("case=G read-only-bad-file");
        assertTrue(fileHandle.setReadOnly(), "fixture file must be read-only");
        trace.add("writable(before)=" + Files.isWritable(file));
        try {
            Attempt attempt = loadAndInit(dir, trace);
            trace.add("DEFECT if overwritten: read-only bad file replaced by rebuilt snapshot");
            record("case-g-read-only", trace);
            assertFalse(attempt.overwritten(),
                    "read-only bad save must not be rebuilt over; decision=" + attempt.decision());
        } finally {
            assertTrue(fileHandle.setWritable(true));
        }
    }

    @Test
    void sameBadFileLoadedTwiceIsNotRebuiltOver() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_h"));
        writeDat(dir, badSaveData(currentFingerprint()));
        byte[] original = raw(dir);
        List<String> trace = new ArrayList<>();
        trace.add("case=H bad-file-loaded-twice original=" + hash(original));
        Attempt first = loadAndInit(dir, trace);
        trace.add("load#1 decision=" + first.decision() + " overwritten=" + first.overwritten());
        Files.write(dat(dir), original);
        trace.add("fixture restored to original bad bytes before load#2 file=" + hash(raw(dir)));
        Attempt second = loadAndInit(dir, trace);
        trace.add("load#2 decision=" + second.decision() + " overwritten=" + second.overwritten());
        trace.add("DEFECT if overwritten: repeated load rebuilt over the same bad file");
        record("case-h-repeat-load", trace);
        assertFalse(first.overwritten(), "first load must not rebuild over bad file");
        assertFalse(second.overwritten(), "second load must not rebuild over bad file");
    }

    @Test
    void missingFileFreshWorldCreatesSnapshotWithoutOverwriting() throws Exception {
        Path dir = Files.createDirectories(temp.resolve("case_i"));
        List<String> trace = new ArrayList<>();
        trace.add("case=I missing-file-fresh-world file(before)=" + hashOrMissing(rawOrMissing(dir)));
        assertFalse(Files.exists(dat(dir)));
        Attempt attempt = loadAndInit(dir, trace);
        CompoundTag after = readData(dir);
        trace.add("created schema=" + after.getInt("schema") + " seed=" + after.getLong("seed")
                + " fingerprint=" + after.getLong("fingerprint"));
        record("case-i-missing-file", trace);
        assertFalse(attempt.overwritten(), "no pre-existing file to overwrite");
        assertTrue(Files.exists(dat(dir)), "fresh world snapshot must be created");
        assertEquals(30, after.getInt("schema"));
        assertEquals(SEED, after.getLong("seed"));
    }
}
