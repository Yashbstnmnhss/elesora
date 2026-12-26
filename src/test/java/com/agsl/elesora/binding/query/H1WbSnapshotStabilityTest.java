package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.binding.compile.BindingCompile;
import com.agsl.elesora.rules.VersionInput;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class H1WbSnapshotStabilityTest {
    private static final long[] SEEDS = {0L, 3854815890466530797L};
    private static final List<String> SAMPLES = List.of(
            "minecraft:raw_iron", "minecraft:raw_gold", "minecraft:raw_copper",
            "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:netherite_ingot",
            "minecraft:bucket", "minecraft:water_bucket");
    private static final long SEED = 4242L;
    private static final long SALT = 7L;
    private static final ElementTable TABLE = new ElementTable(SEED, List.of());
    private static final VersionInput BASE = VersionInput.of(100L, 55L);
    private static final ResourceLocation TARGET =
            ResourceLocation.fromNamespaceAndPath("elesora", "h1_wb_c08_target");
    private static final ResourceLocation SECOND =
            ResourceLocation.fromNamespaceAndPath("elesora", "h1_wb_c08_second");
    private static final ResourceLocation ROOT = ResourceLocation.parse("minecraft:iron_ingot");
    private static final ResourceLocation GOLD = ResourceLocation.parse("minecraft:gold_ingot");
    private static final ResourceLocation STICK = ResourceLocation.parse("minecraft:stick");
    private static final Path OUT = Path.of("build", "h1-wb-c08-snapshot");
    private static final Set<String> TRACKED_KEYS = Set.of(
            "seed", "fingerprint", "identity_fingerprint", "presentation_hash",
            "schema", "recipes", "compositions", "parts", "roots");

    private Map<ResourceLocation, List<ElementCount>> compositionsBefore;
    private Map<ResourceLocation, List<ResourceLocation>> partsBefore;
    private Map<ResourceLocation, ResourceLocation> rootsBefore;

    @BeforeEach
    void rememberState() {
        compositionsBefore = CompositionStore.all();
        partsBefore = PartLedger.slotsAll();
        rootsBefore = RootHolder.all();
        CompositionSolver.clear();
        CompositionStore.clear();
        PartLedger.clear();
        RootHolder.clear();
    }

    @AfterEach
    void restoreState() {
        CompositionSolver.clear();
        CompositionStore.clear();
        compositionsBefore.forEach(CompositionStore::put);
        PartLedger.clear();
        partsBefore.forEach(PartLedger::put);
        RootHolder.set(rootsBefore);
    }

    @Test
    void c08SameSeedSampleOrderPermutationKeepsOrderedSemantics() throws IOException {
        List<String> reversed = new ArrayList<>(SAMPLES);
        Collections.reverse(reversed);
        List<String> rotated = new ArrayList<>(SAMPLES);
        Collections.rotate(rotated, 3);

        StringBuilder evidence = new StringBuilder();
        for (long seed : SEEDS) {
            Map<String, String> forward = sampleRows(seed, SAMPLES);
            Map<String, String> backward = sampleRows(seed, reversed);
            Map<String, String> rotatedRows = sampleRows(seed, rotated);

            assertEquals(SAMPLES, List.copyOf(forward.keySet()));
            assertEquals(reversed, List.copyOf(backward.keySet()));
            assertEquals(rotated, List.copyOf(rotatedRows.keySet()));
            assertEquals(forward, backward, "per-sample semantics changed under reversed order");
            assertEquals(forward, rotatedRows, "per-sample semantics changed under rotated order");
            assertEquals(orderedReport(forward), orderedReport(backward));
            assertEquals(orderedReport(forward), orderedReport(rotatedRows));

            evidence.append("seed=").append(seed).append('\n');
            evidence.append("orderForward=").append(SAMPLES).append('\n');
            evidence.append("orderReversed=").append(reversed).append('\n');
            evidence.append("orderRotated=").append(rotated).append('\n');
            evidence.append("orderedSemanticsEqual=true\n");
            evidence.append(orderedReport(forward));
            write("c08-seed-" + seed + ".txt", evidence.toString());
            evidence.setLength(0);
        }
    }

    @Test
    void c08InsertionOrderDoesNotChangeSnapshotSaveOrDecision() throws IOException {
        List<ResourceLocation> forwardIds = List.of(TARGET, SECOND);
        List<ResourceLocation> reversedIds = List.of(SECOND, TARGET);
        CompoundTag forwardTag = captureInInsertionOrder(forwardIds);
        CompoundTag reversedTag = captureInInsertionOrder(reversedIds);

        assertEquals(forwardTag, reversedTag, "map insertion order changed saved snapshot bytes");
        assertEquals(semanticText(forwardTag), semanticText(reversedTag));
        assertEquals(trackedPresent(forwardTag), trackedPresent(reversedTag));

        BindingSavedData forward = BindingSavedData.load(forwardTag, null);
        BindingSavedData reversed = BindingSavedData.load(reversedTag, null);
        assertEquals(List.of(SECOND, TARGET), forward.ids());
        assertEquals(forward.ids(), reversed.ids());
        assertEquals(forward.decide(SEED, SALT, BASE), reversed.decide(SEED, SALT, BASE));
        VersionInput presentationChanged = VersionInput.of(BASE.presentationHash() + 1L, BASE.identityHash());
        assertEquals(forward.decide(SEED, SALT, presentationChanged),
                reversed.decide(SEED, SALT, presentationChanged));
        VersionInput identityChanged = VersionInput.of(BASE.presentationHash(), BASE.identityHash() + 1L);
        assertEquals(forward.decide(SEED, SALT, identityChanged),
                reversed.decide(SEED, SALT, identityChanged));

        String evidence = "forwardIds=" + forwardTag.getList("compositions", Tag.TAG_COMPOUND).size()
                + "\nreversedEqualsForward=" + forwardTag.equals(reversedTag)
                + "\nsemantic=" + semanticText(forwardTag)
                + "presentKeys=" + trackedPresent(forwardTag) + '\n';
        write("c08-insertion-order.txt", evidence);
    }

    @Test
    void c08CompileScopeAndRuntimeQuerySnapshotStayDistinct() throws IOException {
        assertFalse(BindingCompile.active(), "compile must be inactive before test");
        CompositionStore.put(TARGET, countsA());
        PartLedger.put(TARGET, List.of(ROOT, STICK));
        RootHolder.set(Map.of(TARGET, ROOT));

        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        long identity = BindingSavedData.identityFingerprint(TABLE, SALT, BASE);
        BindingSavedData saved = new BindingSavedData();
        BindingSavedData.VersionDecision[] insideDecision = new BindingSavedData.VersionDecision[1];
        BindingCompile.scoped(scope -> {
            assertTrue(BindingCompile.active());
            saved.capture(SEED, combined, identity, BASE.presentationHash());
            assertTrue(BindingCompile.active(), "capturing compile snapshot must stay in compile scope");
            BindingSavedData loaded = BindingSavedData.load(saved.save(new CompoundTag(), null), null);
            assertTrue(BindingCompile.active(), "loading snapshot must not change compile state");
            insideDecision[0] = loaded.decide(SEED, SALT, BASE);
            assertTrue(BindingCompile.active(), "version decision must not change compile state");
        });
        assertFalse(BindingCompile.active(), "compile scope must close");
        assertEquals(BindingSavedData.Decision.KEEP, insideDecision[0].decision());
        assertTrue(insideDecision[0].detail().contains("version unchanged"));

        BindingView view = BindingView.capture();
        assertFalse(BindingCompile.active(), "runtime query view must not start compile");
        assertTrue(view.matches(CompositionStore.revision()));
        assertEquals(countsA(), view.identity(TARGET).orElseThrow());

        CompoundTag frozen = saved.save(new CompoundTag(), null);
        CompositionStore.clear();
        CompositionStore.put(TARGET, countsB());
        long mutatedRevision = CompositionStore.revision();
        assertTrue(mutatedRevision > view.version());
        assertEquals(countsA(), view.identity(TARGET).orElseThrow(),
                "old runtime query snapshot must remain immutable after store mutation");
        BindingView current = BindingView.capture();
        assertFalse(BindingCompile.active());
        assertTrue(current.matches(mutatedRevision));
        assertEquals(countsB(), current.identity(TARGET).orElseThrow());
        assertEquals(frozen, saved.save(new CompoundTag(), null),
                "saved compile snapshot must not follow runtime store mutation");

        saved.apply();
        assertFalse(BindingCompile.active(), "applying saved snapshot must not begin compile");
        BindingView restored = BindingView.capture();
        assertEquals(countsA(), restored.identity(TARGET).orElseThrow(),
                "runtime query must observe the snapshot after apply");
        assertEquals(List.of(ROOT, STICK), restored.parts(TARGET).orElseThrow());
        assertEquals(ROOT, restored.source(TARGET).orElseThrow());

        String evidence = "compileActiveInsideScope=true\ncompileActiveAfterScope=false\n"
                + "viewVersion=" + view.version() + "\nmutatedRevision=" + mutatedRevision + "\n"
                + "oldViewStayed=" + countsA() + "\ncurrentView=" + current.identity(TARGET).orElseThrow()
                + "\nfrozenSnapshotUnchanged=true\nafterApplyView=" + restored.identity(TARGET).orElseThrow()
                + "\n";
        write("c08-compile-query.txt", evidence);
    }

    @Test
    void c09CurrentSnapshotRoundTripPreservesSemanticFieldsAndVersion() throws IOException {
        populateFixture();
        int recipes = RecipeGraph.outputCount();
        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        long identity = BindingSavedData.identityFingerprint(TABLE, SALT, BASE);
        BindingSavedData data = new BindingSavedData();
        data.capture(SEED, combined, identity, BASE.presentationHash());
        CompoundTag first = data.save(new CompoundTag(), null);
        BindingSavedData restored = BindingSavedData.load(first, null);
        CompoundTag second = restored.save(new CompoundTag(), null);

        assertEquals(first, second, "current snapshot must round-trip byte-for-byte");
        assertEquals(semanticText(first), semanticText(second));
        assertEquals(trackedPresent(first), trackedPresent(second));
        assertEquals(32, first.getInt("schema"));
        assertEquals(32, restored.schema());
        assertEquals(SEED, restored.seed());
        assertEquals(combined, restored.fingerprint());
        assertEquals(identity, restored.identityFingerprint());
        assertEquals(BASE.presentationHash(), restored.presentationHash());
        assertTrue(restored.splitVersion());
        assertEquals(recipes, restored.recipes());
        assertEquals(2, restored.compositions());
        assertEquals(2, restored.parts());
        assertEquals(2, restored.roots());
        assertTrue(restored.matches(SEED, combined));
        assertFalse(restored.stale(SEED, combined));
        assertFalse(restored.matches(SEED + 1L, combined));
        assertTrue(restored.stale(SEED + 1L, combined));

        BindingSavedData.VersionDecision same = restored.decide(SEED, SALT, BASE);
        assertEquals(BindingSavedData.Decision.KEEP, same.decision());
        assertTrue(same.detail().contains("version unchanged"));

        VersionInput presentationChanged = VersionInput.of(BASE.presentationHash() + 1L, BASE.identityHash());
        assertNotEquals(combined, BindingSavedData.combinedFingerprint(TABLE, SALT, presentationChanged));
        assertEquals(identity, BindingSavedData.identityFingerprint(TABLE, SALT, presentationChanged));
        BindingSavedData.VersionDecision display = restored.decide(SEED, SALT, presentationChanged);
        assertEquals(BindingSavedData.Decision.KEEP, display.decision());
        assertTrue(display.detail().contains("presentation-only"));
        assertEquals(combined, restored.fingerprint(), "presentation decision must not rewrite saved version");

        VersionInput identityChanged = VersionInput.of(BASE.presentationHash(), BASE.identityHash() + 1L);
        assertNotEquals(combined, BindingSavedData.combinedFingerprint(TABLE, SALT, identityChanged));
        assertNotEquals(identity, BindingSavedData.identityFingerprint(TABLE, SALT, identityChanged));
        BindingSavedData.VersionDecision changed = restored.decide(SEED, SALT, identityChanged);
        assertEquals(BindingSavedData.Decision.KEEP_AND_REPORT, changed.decision());
        assertTrue(changed.detail().contains("identity"));
        assertEquals(combined, restored.fingerprint(), "identity decision must preserve saved snapshot");

        BindingSavedData.VersionDecision seedMismatch = restored.decide(SEED + 1L, SALT, BASE);
        assertEquals(BindingSavedData.Decision.UNRECOVERABLE, seedMismatch.decision());
        assertTrue(seedMismatch.detail().contains("seed/schema"));

        String evidence = "schema=31\nrecipes=" + recipes + "\n"
                + "combinedFingerprint=" + combined + "\nidentityFingerprint=" + identity
                + "\npresentationHash=" + BASE.presentationHash() + "\n"
                + "decisionSame=" + same + "\ndecisionPresentation=" + display
                + "\ndecisionIdentity=" + changed + "\ndecisionSeedMismatch=" + seedMismatch
                + "\n" + semanticText(first);
        write("c09-current-roundtrip.txt", evidence);
    }

    @Test
    void c09Schema29RoundTripsWithoutSchemaBumpOrWorldRewrite() throws IOException {
        CompoundTag old = schema29Tag();
        CompositionStore.put(TARGET, countsB());

        BindingSavedData restored = BindingSavedData.load(old, null);
        CompoundTag resaved = restored.save(new CompoundTag(), null);

        assertEquals(old, resaved, "schema 29 fixture must round-trip unchanged");
        assertEquals(semanticText(old), semanticText(resaved));
        assertEquals(trackedPresent(old), trackedPresent(resaved));
        assertEquals(29, restored.schema());
        assertEquals(29, resaved.getInt("schema"));
        assertEquals(77L, restored.seed());
        assertEquals(88L, restored.fingerprint());
        assertEquals(4, restored.recipes());
        assertFalse(restored.splitVersion());
        assertEquals(0L, restored.identityFingerprint());
        assertEquals(0L, restored.presentationHash());
        assertFalse(resaved.contains("identity_fingerprint"));
        assertFalse(resaved.contains("presentation_hash"));
        assertTrue(restored.ids().contains(TARGET));
        assertEquals(List.of(new ElementCount(5, 0, 3)),
                countsOf(resaved.getList("compositions", Tag.TAG_COMPOUND), TARGET));
        assertEquals(List.of(STICK), slotsOf(partsEntry(resaved, TARGET)));

        BindingSavedData.VersionDecision decision = restored.decide(77L, SALT, BASE);
        assertEquals(BindingSavedData.Decision.UNRECOVERABLE, decision.decision());
        assertEquals(88L, restored.fingerprint(), "decision must not rewrite old fingerprint");
        assertEquals(29, restored.schema(), "decision must not raise old schema");
        assertEquals(countsB(), CompositionStore.get(TARGET),
                "reading/deciding old snapshot must not update existing world composition");
        assertFalse(restored.matches(77L, 88L));
        assertFalse(restored.seedMatches(77L));
        assertTrue(restored.stale(77L, 88L));

        String evidence = "inputSchema=29\noutputSchema=" + restored.schema()
                + "\nroundTripExact=" + old.equals(resaved)
                + "\ndecision=" + decision
                + "\nmatches=" + restored.matches(77L, 88L)
                + "\nseedMatches=" + restored.seedMatches(77L)
                + "\nstale=" + restored.stale(77L, 88L)
                + "\nstoreAfter=" + CompositionStore.get(TARGET)
                + "\n" + semanticText(resaved);
        write("c09-schema29.txt", evidence);
    }

    @Test
    void c09Schema30WithoutSplitFieldsPreservedButIncompatible() throws IOException {
        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        CompoundTag legacy = new CompoundTag();
        legacy.putLong("seed", SEED);
        legacy.putLong("fingerprint", combined);
        legacy.putInt("schema", 30);
        legacy.putInt("recipes", 3);
        putCompositions(legacy, Map.of(TARGET, countsA()));
        putParts(legacy, Map.of(TARGET, List.of(ROOT, STICK)));
        putRoots(legacy, Map.of(TARGET, ROOT));

        BindingSavedData restored = BindingSavedData.load(legacy, null);
        CompoundTag resaved = restored.save(new CompoundTag(), null);

        assertEquals(legacy, resaved);
        assertFalse(restored.seedMatches(SEED));
        assertFalse(restored.matches(SEED, combined));
        assertTrue(restored.stale(SEED, combined));
        assertFalse(restored.splitVersion());
        assertFalse(resaved.contains("identity_fingerprint"));
        assertFalse(resaved.contains("presentation_hash"));

        BindingSavedData.VersionDecision decision = restored.decide(SEED, SALT, BASE);
        assertEquals(BindingSavedData.Decision.UNRECOVERABLE, decision.decision());
        assertTrue(decision.detail().contains("no identity/presentation"));
        assertEquals(SEED, restored.seed());
        assertEquals(combined, restored.fingerprint());

        String evidence = "legacySplit=false\nseedMatches=false\nmatches=false\nstale=true\n"
                + "decision=" + decision + "\nresaveGainedSplitFields=false\n"
                + "schema30 preserved but incompatible with schema31\n"
                + semanticText(resaved);
        write("c09-legacy-no-split.txt", evidence);
    }

    @Test
    void c09MissingSchemaKeepsZeroAndIsUnrecoverable() throws IOException {
        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        long identity = BindingSavedData.identityFingerprint(TABLE, SALT, BASE);
        CompoundTag missingSchema = new CompoundTag();
        missingSchema.putLong("seed", SEED);
        missingSchema.putLong("fingerprint", combined);
        missingSchema.putLong("identity_fingerprint", identity);
        missingSchema.putLong("presentation_hash", BASE.presentationHash());
        missingSchema.putInt("recipes", 2);
        putCompositions(missingSchema, Map.of(TARGET, countsA()));

        BindingSavedData restored = BindingSavedData.load(missingSchema, null);
        CompoundTag resaved = restored.save(new CompoundTag(), null);

        assertEquals(0, restored.schema());
        assertEquals(0, resaved.getInt("schema"));
        assertTrue(restored.splitVersion());
        assertEquals(SEED, restored.seed());
        assertEquals(combined, restored.fingerprint());
        assertEquals(identity, restored.identityFingerprint());
        assertEquals(BASE.presentationHash(), restored.presentationHash());
        assertEquals(2, restored.recipes());
        assertEquals(0, restored.parts());
        assertEquals(0, restored.roots());
        assertEquals(0, resaved.getList("parts", Tag.TAG_COMPOUND).size());
        assertEquals(0, resaved.getList("roots", Tag.TAG_COMPOUND).size());

        BindingSavedData.VersionDecision decision = restored.decide(SEED, SALT, BASE);
        assertEquals(BindingSavedData.Decision.UNRECOVERABLE, decision.decision());
        assertTrue(decision.detail().contains("seed/schema"));
        assertEquals(0, restored.schema());
        assertFalse(restored.matches(SEED, combined));
        assertTrue(restored.stale(SEED, combined));

        String evidence = "inputSchema=missing\noutputSchema=0\noutputRecipes=2\n"
                + "outputParts=" + restored.parts() + "\noutputRoots=" + restored.roots()
                + "\ndecision=" + decision + "\nmatches=false\nstale=true\n"
                + "inputKeys=" + trackedPresent(missingSchema) + "\noutputKeys=" + trackedPresent(resaved) + "\n"
                + semanticText(resaved);
        write("c09-missing-schema.txt", evidence);
    }

    @Test
    void c09LegacySparseSnapshotPreservedExactly() throws IOException {
        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        long identity = BindingSavedData.identityFingerprint(TABLE, SALT, BASE);
        CompoundTag sparse = new CompoundTag();
        sparse.putLong("seed", SEED);
        sparse.putLong("fingerprint", combined);
        sparse.putLong("identity_fingerprint", identity);
        sparse.putLong("presentation_hash", BASE.presentationHash());
        sparse.putInt("schema", 30);
        putCompositions(sparse, Map.of(TARGET, countsA()));

        BindingSavedData restored = BindingSavedData.load(sparse, null);
        CompoundTag resaved = restored.save(new CompoundTag(), null);

        assertEquals(0, restored.recipes());
        assertEquals(0, restored.parts());
        assertEquals(0, restored.roots());
        assertEquals(30, restored.schema());
        assertEquals(30, resaved.getInt("schema"));
        assertEquals(0, resaved.getInt("recipes"));
        assertFalse(resaved.contains("recipes", Tag.TAG_INT));
        assertFalse(resaved.contains("parts", Tag.TAG_LIST));
        assertFalse(resaved.contains("roots", Tag.TAG_LIST));
        assertEquals(sparse, resaved);
        assertFalse(restored.matches(SEED, combined));
        BindingSavedData.VersionDecision decision = restored.decide(SEED, SALT, BASE);
        assertEquals(BindingSavedData.Decision.UNRECOVERABLE, decision.decision());
        assertTrue(decision.detail().contains("seed/schema"));

        String evidence = "inputKeys=" + trackedPresent(sparse) + "\noutputKeys=" + trackedPresent(resaved)
                + "\nrecipes=0\nparts=0\nroots=0\nschema=30\ndecision=" + decision + "\n"
                + semanticText(resaved);
        write("c09-missing-collections.txt", evidence);
    }

    @Test
    void c09PartialSplitFieldsPreservedButDecisionUnrecoverable() throws IOException {
        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        long identity = BindingSavedData.identityFingerprint(TABLE, SALT, BASE);
        CompoundTag partial = new CompoundTag();
        partial.putLong("seed", SEED);
        partial.putLong("fingerprint", combined);
        partial.putLong("identity_fingerprint", identity);
        partial.putInt("schema", 30);
        partial.putInt("recipes", 1);
        putCompositions(partial, Map.of(TARGET, countsA()));

        BindingSavedData restored = BindingSavedData.load(partial, null);
        CompoundTag resaved = restored.save(new CompoundTag(), null);

        assertFalse(restored.splitVersion());
        assertEquals(0L, restored.identityFingerprint());
        assertEquals(0L, restored.presentationHash());
        assertTrue(resaved.contains("identity_fingerprint"),
                "legacy metadata must be preserved exactly");
        assertEquals(partial, resaved);
        assertFalse(resaved.contains("presentation_hash"));
        assertFalse(restored.matches(SEED, combined));
        BindingSavedData.VersionDecision decision = restored.decide(SEED, SALT, BASE);
        assertEquals(BindingSavedData.Decision.UNRECOVERABLE, decision.decision());
        assertTrue(decision.detail().contains("no identity/presentation"));

        String evidence = "inputHadIdentityFingerprint=true\ninputHadPresentationHash=false\n"
                + "splitAfterLoad=false\nidentityAfterLoad=0\npresentationAfterLoad=0\n"
                + "resaveHasIdentityFingerprint=" + resaved.contains("identity_fingerprint")
                + "\nmatches=" + restored.matches(SEED, combined)
                + "\ndecision=" + decision + "\n"
                + "partial legacy metadata retained but incompatible\n"
                + "inputKeys=" + trackedPresent(partial) + "\noutputKeys=" + trackedPresent(resaved) + "\n"
                + semanticText(resaved);
        write("c09-partial-split.txt", evidence);
    }

    @Test
    void c09MissingLegacyCompositionsStillRetainArchive() throws IOException {
        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        long identity = BindingSavedData.identityFingerprint(TABLE, SALT, BASE);
        CompoundTag noCompositions = new CompoundTag();
        noCompositions.putLong("seed", SEED);
        noCompositions.putLong("fingerprint", combined);
        noCompositions.putLong("identity_fingerprint", identity);
        noCompositions.putLong("presentation_hash", BASE.presentationHash());
        noCompositions.putInt("schema", 30);
        noCompositions.putInt("recipes", 5);
        putParts(noCompositions, Map.of(TARGET, List.of(STICK)));
        putRoots(noCompositions, Map.of(TARGET, GOLD));

        BindingSavedData restored = BindingSavedData.load(noCompositions, null);
        CompoundTag resaved = restored.save(new CompoundTag(), null);

        assertFalse(restored.hasSnapshot());
        assertTrue(restored.hasSavedArchive());
        assertThrows(IllegalStateException.class, restored::apply);
        assertEquals(0, restored.compositions());
        assertEquals(1, restored.parts());
        assertEquals(1, restored.roots());
        assertEquals(30, restored.schema());
        assertEquals(30, resaved.getInt("schema"));
        assertFalse(resaved.contains("compositions", Tag.TAG_LIST));
        assertEquals(noCompositions, resaved);
        assertEquals(0, resaved.getList("compositions", Tag.TAG_COMPOUND).size());
        BindingSavedData.VersionDecision decision = restored.decide(SEED, SALT, BASE);
        assertEquals(BindingSavedData.Decision.UNRECOVERABLE, decision.decision());
        assertFalse(decision.detail().contains("no saved snapshot"));
        assertFalse(restored.matches(SEED, combined));
        assertFalse(restored.stale(SEED, combined));

        String evidence = "compositions=missing\nhasSnapshot=false\npartsRetained=" + restored.parts()
                + "\nrootsRetained=" + restored.roots() + "\nschema=30\n"
                + "decision=" + decision + "\nmatches=false\nstale=false\n"
                + "missing compositions do not make legacy archive a fresh world\n"
                + "inputKeys=" + trackedPresent(noCompositions) + "\noutputKeys=" + trackedPresent(resaved) + "\n"
                + semanticText(resaved);
        write("c09-missing-compositions.txt", evidence);
    }

    private static Map<String, String> sampleRows(long seed, List<String> order) {
        ElementTable table = ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        CompositionSolver.clear();
        Map<String, String> rows = new LinkedHashMap<>();
        for (String sample : order) {
            Optional<List<ElementCount>> solved = CompositionSolver.solve(table, sample);
            if (solved.isEmpty() || solved.get().isEmpty()) {
                rows.put(sample, "unknown");
                continue;
            }
            List<ElementCount> counts = solved.get();
            rows.put(sample, "KNOWN formula=" + CompositionSolver.formula(table, counts)
                    + " mass=" + String.format(Locale.ROOT, "%.6f", CompositionSolver.molarMass(table, counts))
                    + " counts=" + countsText(counts));
        }
        return rows;
    }

    private static String orderedReport(Map<String, String> rows) {
        StringBuilder out = new StringBuilder();
        for (String key : new TreeMap<>(rows).keySet()) {
            out.append(key).append(' ').append(rows.get(key)).append('\n');
        }
        return out.toString();
    }

    private static String countsText(List<ElementCount> counts) {
        StringBuilder out = new StringBuilder();
        for (ElementCount entry : counts) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(entry.elementIndex());
            if (entry.variantId() != ElementCount.MAIN_VARIANT) {
                out.append('#').append(entry.variantId());
            }
            out.append(':').append(entry.count());
        }
        return out.toString();
    }

    private static CompoundTag captureInInsertionOrder(List<ResourceLocation> ids) {
        CompositionStore.clear();
        PartLedger.clear();
        RootHolder.clear();
        Map<ResourceLocation, List<ElementCount>> compositions = new LinkedHashMap<>();
        Map<ResourceLocation, List<ResourceLocation>> parts = new LinkedHashMap<>();
        Map<ResourceLocation, ResourceLocation> roots = new LinkedHashMap<>();
        for (ResourceLocation id : ids) {
            if (id.equals(TARGET)) {
                compositions.put(id, countsA());
                parts.put(id, List.of(ROOT, STICK, ROOT));
                roots.put(id, ROOT);
            } else {
                compositions.put(id, List.of(new ElementCount(9, 0, 2)));
                parts.put(id, List.of(STICK));
                roots.put(id, GOLD);
            }
        }
        compositions.forEach(CompositionStore::put);
        parts.forEach(PartLedger::put);
        RootHolder.set(roots);
        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        long identity = BindingSavedData.identityFingerprint(TABLE, SALT, BASE);
        BindingSavedData data = new BindingSavedData();
        data.capture(SEED, combined, identity, BASE.presentationHash());
        return data.save(new CompoundTag(), null);
    }

    private static void populateFixture() {
        CompositionStore.put(TARGET, countsA());
        CompositionStore.put(SECOND, List.of(new ElementCount(9, 0, 2)));
        PartLedger.put(TARGET, List.of(ROOT, STICK, ROOT));
        PartLedger.put(SECOND, List.of(STICK));
        Map<ResourceLocation, ResourceLocation> roots = new LinkedHashMap<>();
        roots.put(TARGET, ROOT);
        roots.put(SECOND, GOLD);
        RootHolder.set(roots);
    }

    private static List<ElementCount> countsA() {
        return List.of(new ElementCount(3, 0, 2), new ElementCount(3, 1, 2));
    }

    private static List<ElementCount> countsB() {
        return List.of(new ElementCount(7, 0, 1));
    }

    private static CompoundTag schema29Tag() {
        CompoundTag old = new CompoundTag();
        old.putLong("seed", 77L);
        old.putLong("fingerprint", 88L);
        old.putInt("schema", 29);
        old.putInt("recipes", 4);
        ListTag compositionList = new ListTag();
        CompoundTag composition = new CompoundTag();
        composition.putString("id", TARGET.toString());
        ListTag counts = new ListTag();
        CompoundTag one = new CompoundTag();
        one.putInt("element", 5);
        one.putInt("count", 3);
        counts.add(one);
        composition.put("counts", counts);
        compositionList.add(composition);
        old.put("compositions", compositionList);
        ListTag partList = new ListTag();
        CompoundTag part = new CompoundTag();
        part.putString("id", TARGET.toString());
        ListTag slots = new ListTag();
        slots.add(StringTag.valueOf(STICK.toString()));
        part.put("slots", slots);
        partList.add(part);
        old.put("parts", partList);
        ListTag rootList = new ListTag();
        CompoundTag root = new CompoundTag();
        root.putString("id", TARGET.toString());
        root.putString("root", ROOT.toString());
        rootList.add(root);
        old.put("roots", rootList);
        return old;
    }

    private static void putCompositions(CompoundTag tag, Map<ResourceLocation, List<ElementCount>> entries) {
        ListTag list = new ListTag();
        for (Map.Entry<ResourceLocation, List<ElementCount>> entry : entries.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("id", entry.getKey().toString());
            ListTag counts = new ListTag();
            for (ElementCount count : entry.getValue()) {
                CompoundTag one = new CompoundTag();
                one.putInt("element", count.elementIndex());
                if (count.variantId() != ElementCount.MAIN_VARIANT) {
                    one.putInt("variant", count.variantId());
                }
                one.putInt("count", count.count());
                counts.add(one);
            }
            item.put("counts", counts);
            list.add(item);
        }
        tag.put("compositions", list);
    }

    private static void putParts(CompoundTag tag, Map<ResourceLocation, List<ResourceLocation>> entries) {
        ListTag list = new ListTag();
        for (Map.Entry<ResourceLocation, List<ResourceLocation>> entry : entries.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("id", entry.getKey().toString());
            ListTag slots = new ListTag();
            for (ResourceLocation slot : entry.getValue()) {
                slots.add(StringTag.valueOf(slot.toString()));
            }
            item.put("slots", slots);
            list.add(item);
        }
        tag.put("parts", list);
    }

    private static void putRoots(CompoundTag tag, Map<ResourceLocation, ResourceLocation> entries) {
        ListTag list = new ListTag();
        for (Map.Entry<ResourceLocation, ResourceLocation> entry : entries.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("id", entry.getKey().toString());
            item.putString("root", entry.getValue().toString());
            list.add(item);
        }
        tag.put("roots", list);
    }

    private static List<ElementCount> countsOf(ListTag compositionList, ResourceLocation target) {
        for (int i = 0; i < compositionList.size(); i++) {
            CompoundTag item = compositionList.getCompound(i);
            if (target.toString().equals(item.getString("id"))) {
                ListTag counts = item.getList("counts", Tag.TAG_COMPOUND);
                List<ElementCount> result = new ArrayList<>();
                for (int j = 0; j < counts.size(); j++) {
                    CompoundTag one = counts.getCompound(j);
                    result.add(new ElementCount(one.getInt("element"), one.getInt("variant"),
                            one.getInt("count")));
                }
                return List.copyOf(result);
            }
        }
        throw new AssertionError("missing composition " + target);
    }

    private static CompoundTag partsEntry(CompoundTag tag, ResourceLocation target) {
        ListTag list = tag.getList("parts", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            if (target.toString().equals(item.getString("id"))) {
                return item;
            }
        }
        throw new AssertionError("missing parts " + target);
    }

    private static List<ResourceLocation> slotsOf(CompoundTag part) {
        ListTag list = part.getList("slots", Tag.TAG_STRING);
        List<ResourceLocation> result = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            result.add(ResourceLocation.parse(list.getString(i)));
        }
        return List.copyOf(result);
    }

    private static String semanticText(CompoundTag tag) {
        StringBuilder out = new StringBuilder();
        out.append("seed=").append(tag.getLong("seed")).append('\n');
        out.append("fingerprint=").append(tag.getLong("fingerprint")).append('\n');
        out.append("identityFingerprint=").append(tag.getLong("identity_fingerprint")).append('\n');
        out.append("presentationHash=").append(tag.getLong("presentation_hash")).append('\n');
        out.append("schema=").append(tag.getInt("schema")).append('\n');
        out.append("recipes=").append(tag.getInt("recipes")).append('\n');
        out.append("split=").append(tag.contains("identity_fingerprint", Tag.TAG_LONG)
                && tag.contains("presentation_hash", Tag.TAG_LONG)).append('\n');

        Map<String, String> compositions = new TreeMap<>();
        ListTag compositionList = tag.getList("compositions", Tag.TAG_COMPOUND);
        for (int i = 0; i < compositionList.size(); i++) {
            CompoundTag item = compositionList.getCompound(i);
            StringBuilder text = new StringBuilder();
            ListTag counts = item.getList("counts", Tag.TAG_COMPOUND);
            for (int j = 0; j < counts.size(); j++) {
                CompoundTag one = counts.getCompound(j);
                if (text.length() > 0) {
                    text.append(',');
                }
                text.append(one.getInt("element")).append('#').append(one.getInt("variant"))
                        .append(':').append(one.getInt("count"));
            }
            compositions.put(item.getString("id"), text.toString());
        }
        out.append("compositions=").append(compositions).append('\n');

        Map<String, String> parts = new TreeMap<>();
        ListTag partList = tag.getList("parts", Tag.TAG_COMPOUND);
        for (int i = 0; i < partList.size(); i++) {
            CompoundTag item = partList.getCompound(i);
            ListTag slots = item.getList("slots", Tag.TAG_STRING);
            List<String> values = new ArrayList<>();
            for (int j = 0; j < slots.size(); j++) {
                values.add(slots.getString(j));
            }
            parts.put(item.getString("id"), values.toString());
        }
        out.append("parts=").append(parts).append('\n');

        Map<String, String> roots = new TreeMap<>();
        ListTag rootList = tag.getList("roots", Tag.TAG_COMPOUND);
        for (int i = 0; i < rootList.size(); i++) {
            CompoundTag item = rootList.getCompound(i);
            roots.put(item.getString("id"), item.getString("root"));
        }
        out.append("roots=").append(roots).append('\n');
        return out.toString();
    }

    private static List<String> trackedPresent(CompoundTag tag) {
        List<String> present = new ArrayList<>();
        for (String key : TRACKED_KEYS) {
            if (tag.contains(key)) {
                present.add(key);
            }
        }
        Collections.sort(present);
        return present;
    }

    private static void write(String name, String content) throws IOException {
        Files.createDirectories(OUT);
        Files.writeString(OUT.resolve(name), content, StandardCharsets.UTF_8);
    }
}
