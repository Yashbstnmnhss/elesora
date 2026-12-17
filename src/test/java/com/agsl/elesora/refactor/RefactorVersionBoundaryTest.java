package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.rules.VersionInput;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorVersionBoundaryTest {
    private static final long SEED = 4242L;
    private static final long SALT = 7L;
    private static final ElementTable TABLE = new ElementTable(SEED, List.of());
    private static final ResourceLocation TARGET =
            ResourceLocation.fromNamespaceAndPath("elesora", "r18_version_boundary");
    private static final VersionInput BASE = VersionInput.of(100L, 55L);

    @AfterEach
    void restore() {
        CompositionStore.clear();
    }

    private static BindingSavedData savedWith(VersionInput input) {
        CompositionStore.put(TARGET, List.of(new ElementCount(3, 0, 2)));
        BindingSavedData data = new BindingSavedData();
        long combined = BindingSavedData.combinedFingerprint(TABLE, SALT, input);
        long identity = BindingSavedData.identityFingerprint(TABLE, SALT, input);
        data.capture(SEED, combined, identity, input.presentationHash());
        return BindingSavedData.load(data.save(new CompoundTag(), null), null);
    }

    @Test
    void legacyFingerprintUsesTheExplicitLoaderVersionInput() {
        VersionInput loaderInput = VersionInput.of(
                RulesReloadListener.contentHash(), com.agsl.elesora.binding.RecipeGraph.fingerprint());
        assertEquals(BindingSavedData.fingerprint(TABLE, SALT),
                BindingSavedData.fingerprint(TABLE, SALT, loaderInput));
        assertNotEquals(BindingSavedData.identityFingerprint(TABLE, SALT, loaderInput),
                BindingSavedData.combinedFingerprint(TABLE, SALT, loaderInput));
    }

    @Test
    void presentationOnlyChangeKeepsTheOldBinding() {
        BindingSavedData saved = savedWith(BASE);
        VersionInput displayChanged = VersionInput.of(999L, BASE.identityHash());
        long oldCombined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        long newCombined = BindingSavedData.combinedFingerprint(TABLE, SALT, displayChanged);
        assertNotEquals(oldCombined, newCombined);

        BindingSavedData.VersionDecision decision = saved.decide(SEED, SALT, displayChanged);

        assertEquals(BindingSavedData.Decision.KEEP, decision.decision());
        assertTrue(decision.detail().contains("presentation"));
        assertEquals(oldCombined, saved.fingerprint(), "old binding must not be rewritten");
        assertTrue(saved.ids().contains(TARGET));
        assertTrue(saved.matches(SEED, oldCombined));
    }

    @Test
    void identityChangeUsesTheNewCandidateForAFreshWorld() {
        BindingSavedData fresh = new BindingSavedData();
        VersionInput candidate = VersionInput.of(200L, 99L);
        BindingSavedData.VersionDecision decision = fresh.decide(SEED, SALT, candidate);

        assertEquals(BindingSavedData.Decision.USE_NEW, decision.decision());
        assertFalse(fresh.hasSnapshot());
        assertNotEquals(BindingSavedData.identityFingerprint(TABLE, SALT, BASE),
                BindingSavedData.identityFingerprint(TABLE, SALT, candidate));

        CompositionStore.put(TARGET, List.of(new ElementCount(3, 1, 2)));
        fresh.capture(SEED, BindingSavedData.combinedFingerprint(TABLE, SALT, candidate),
                BindingSavedData.identityFingerprint(TABLE, SALT, candidate), candidate.presentationHash());
        BindingSavedData saved = BindingSavedData.load(fresh.save(new CompoundTag(), null), null);

        assertEquals(candidate.presentationHash(), saved.presentationHash());
        assertEquals(BindingSavedData.identityFingerprint(TABLE, SALT, candidate), saved.identityFingerprint());
        assertEquals(BindingSavedData.combinedFingerprint(TABLE, SALT, candidate), saved.fingerprint());
        assertTrue(saved.ids().contains(TARGET));
    }

    @Test
    void identityChangeKeepsTheOldWorldSnapshotAndReports() {
        BindingSavedData saved = savedWith(BASE);
        long oldCombined = BindingSavedData.combinedFingerprint(TABLE, SALT, BASE);
        VersionInput identityChanged = VersionInput.of(BASE.presentationHash(), 99L);

        BindingSavedData.VersionDecision decision = saved.decide(SEED, SALT, identityChanged);

        assertEquals(BindingSavedData.Decision.KEEP_AND_REPORT, decision.decision());
        assertTrue(decision.detail().contains("identity"));
        assertEquals(oldCombined, saved.fingerprint(), "old snapshot must be preserved, not rewritten");
        assertTrue(saved.ids().contains(TARGET));
        assertFalse(saved.matches(SEED, BindingSavedData.combinedFingerprint(TABLE, SALT, identityChanged)));
    }

    @Test
    void oldSaveWithoutSplitParametersIsUnrecoverable() {
        CompoundTag old = new CompoundTag();
        old.putLong("seed", SEED);
        old.putLong("fingerprint", 88L);
        old.putInt("schema", 30);
        old.putInt("recipes", 1);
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

        BindingSavedData saved = BindingSavedData.load(old, null);

        assertTrue(saved.ids().contains(TARGET), "old reader must still read the snapshot");
        assertFalse(saved.splitVersion());
        BindingSavedData.VersionDecision decision = saved.decide(SEED, SALT, BASE);
        assertEquals(BindingSavedData.Decision.UNRECOVERABLE, decision.decision());
        assertTrue(decision.detail().contains("no identity/presentation"));
        CompoundTag resaved = saved.save(new CompoundTag(), null);
        assertFalse(resaved.contains("identity_fingerprint"), "old format must not gain split fields");
        assertFalse(resaved.contains("presentation_hash"), "old format must not gain split fields");
    }

    @Test
    void splitVersionSurvivesSaveAndLoad() {
        BindingSavedData saved = savedWith(BASE);
        assertTrue(saved.splitVersion());
        assertEquals(BASE.presentationHash(), saved.presentationHash());
        assertEquals(BindingSavedData.identityFingerprint(TABLE, SALT, BASE), saved.identityFingerprint());
        assertTrue(saved.save(new CompoundTag(), null).contains("identity_fingerprint", Tag.TAG_LONG));
        assertTrue(saved.save(new CompoundTag(), null).contains("presentation_hash", Tag.TAG_LONG));
    }
}
