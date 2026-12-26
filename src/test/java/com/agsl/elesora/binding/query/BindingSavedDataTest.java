package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.BundleComponentStore;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.BundleHolder;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.MaterialIdentity;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BindingSavedDataTest {
    @AfterEach
    void reset() {
        CompositionStore.clear();
        BundleComponentStore.clear();
        BundleHolder.set(Map.of());
        PartLedger.clear();
        CompositionSolver.clear();
        RootHolder.clear();
        com.agsl.elesora.binding.ComponentHolder.clear();
    }

    @Test
    void retainsCompileDiagnosticsWithoutTreatingRestoredForcesAsOriginalEvidence() {
        var a=ResourceLocation.parse("elesora:diagnostic_a");var b=ResourceLocation.parse("elesora:diagnostic_b");
        var counts=List.of(new ElementCount(2,0,3));
        CompositionStore.put(a,counts);CompositionStore.put(b,counts);CompositionSolver.force(a,counts);
        com.agsl.elesora.binding.ComponentHolder.set(List.of(List.of(a,b)));
        var archive=new BindingSavedData();archive.capture(42L,123L);var tag=archive.save(new CompoundTag(),null);
        var loaded=BindingSavedData.load(tag,null);loaded.apply();
        assertNotNull(CompositionSolver.forced(b)); // restore mechanism, not original compile evidence
        assertTrue(loaded.diagnosticsRecorded());assertTrue(loaded.compileDiagnostic(a).orElseThrow().forced());
        assertFalse(loaded.compileDiagnostic(b).orElseThrow().forced());assertEquals(List.of(a,b),loaded.compileDiagnostic(b).orElseThrow().component());
        assertEquals(tag,loaded.save(new CompoundTag(),null));
        tag.remove("compile_diagnostics");var old=BindingSavedData.load(tag,null);
        assertFalse(old.diagnosticsRecorded());assertTrue(old.compileDiagnostic(a).isEmpty());
        assertFalse(old.save(new CompoundTag(),null).contains("compile_diagnostics"));
        assertEquals(loaded.witnessFingerprint(),old.witnessFingerprint());
    }

    @Test
    void roundTripsCompositionsAndParts() {
        ResourceLocation sword = ResourceLocation.parse("minecraft:iron_sword");
        ResourceLocation ingot = ResourceLocation.parse("minecraft:iron_ingot");
        ResourceLocation stick = ResourceLocation.parse("minecraft:stick");
        CompositionStore.put(sword, List.of(new ElementCount(3, 2), new ElementCount(7, 1)));
        PartLedger.put(sword, List.of(ingot, ingot, ingot, stick));
        RootHolder.set(Map.of(sword, ingot));

        BindingSavedData data = new BindingSavedData();
        data.capture(42L, 123L);
        CompoundTag tag = data.save(new CompoundTag(), null);
        BindingSavedData loaded = BindingSavedData.load(tag, null);

        assertTrue(loaded.matches(42L, 123L));
        assertFalse(loaded.matches(43L, 123L));
        assertFalse(loaded.matches(42L, 124L));
        assertFalse(loaded.stale(42L, 123L));
        assertTrue(loaded.stale(42L, 124L));
        assertEquals(1, loaded.compositions());
        assertEquals(1, loaded.parts());

        loaded.apply();
        assertEquals(2, CompositionStore.get(sword).size());
        assertEquals(List.of(ingot, ingot, ingot, stick), PartLedger.slotsOf(sword));
        assertEquals(2, PartLedger.partsOf(sword).size());
        assertEquals(ingot, RootHolder.rootOf(sword));
    }

    @Test
    void keepsTraitsAcrossSnapshotAndReload() {
        var oak = ResourceLocation.parse("elesora:oak_test");
        var birch = ResourceLocation.parse("elesora:birch_test");
        var wood = ResourceLocation.parse("elesora:wood_species");
        var species = new SpeciesIdentity(
                List.of(new ElementCount(3, 2)), Optional.of(15L));
        var a = new BindingIdentity(species, new TraitSet(Map.of(
                wood, new TraitValue.Symbol(oak))));
        var b = new BindingIdentity(species, new TraitSet(Map.of(
                wood, new TraitValue.Symbol(birch))));
        assertTrue(a.sameSpecies(b));
        assertNotEquals(a, b);

        CompositionStore.putIdentity(oak, a);
        CompositionStore.putIdentity(birch, b);
        assertNotEquals(MaterialIdentity.of(oak), MaterialIdentity.of(birch));
        var view = BindingView.capture();

        var data = new BindingSavedData();
        data.capture(42L, 123L);
        var tag = data.save(new CompoundTag(), null);
        assertEquals(32, tag.getInt("schema"));

        CompositionStore.put(oak, List.of(new ElementCount(3, 3)));
        assertEquals(a, view.bindingIdentity(oak).orElseThrow());
        assertEquals(a.traits(),
                CompositionStore.identityOf(oak).orElseThrow().traits());
        assertTrue(CompositionStore.identityOf(oak).orElseThrow()
                .species().structureHash().isEmpty());

        BindingSavedData.load(tag, null).apply();
        assertEquals(a, CompositionStore.identityOf(oak).orElseThrow());
        assertEquals(b, CompositionStore.identityOf(birch).orElseThrow());
    }

    @Test
    void legacySnapshotIsPreservedAndCannotBeAppliedAsCurrentIdentity() {
        var tag = new CompoundTag();
        tag.putInt("schema", 30);
        tag.putLong("seed", 42L);
        tag.putLong("fingerprint", 123L);
        var item = new CompoundTag();
        item.putString("id", "elesora:legacy");
        var atom = new CompoundTag();
        atom.putInt("element", 3);
        atom.putInt("count", 2);
        var counts = new ListTag();
        counts.add(atom);
        item.put("counts", counts);
        var compositions = new ListTag();
        compositions.add(item);
        tag.put("compositions", compositions);
        var loaded = BindingSavedData.load(tag, null);
        assertTrue(loaded.hasSavedArchive());
        assertFalse(loaded.seedMatches(42L));
        assertEquals(tag, loaded.save(new CompoundTag(), null));
        var sentinel = ResourceLocation.parse("elesora:sentinel");
        CompositionStore.put(sentinel, List.of(new ElementCount(4, 1)));
        assertThrows(IllegalStateException.class, loaded::apply);
        assertFalse(CompositionStore.get(sentinel).isEmpty());
    }

    @Test
    void frozenFamilyComponentsRoundTripAndCannotBeOmitted() {
        var item = ResourceLocation.parse("elesora:sample");
        CompositionStore.put(item, List.of(new ElementCount(2, 1)));
        var family = List.of(new ElementCount(3, 2, 4), new ElementCount(7, 1));
        BundleComponentStore.install(Map.of("elesora:virtual_matrix", family, "elesora:unresolved", List.of()));
        var bundle = Bundle.normalize(Map.of("elesora:virtual_matrix", 0.42, "elesora:unresolved", 0.58));
        BundleHolder.set(Map.of(item, bundle));
        var data = new BindingSavedData();
        data.capture(42L, 123L);
        var tag = data.save(new CompoundTag(), null);
        BundleComponentStore.clear();
        BundleHolder.set(Map.of(item, Bundle.of("elesora:other", 1.0)));
        BindingSavedData.load(tag, null).apply();
        assertEquals(bundle, BundleHolder.bundleOf(item));
        assertTrue(BundleComponentStore.frozen());
        assertEquals(family, BundleComponentStore.get("elesora:virtual_matrix").orElseThrow());
        assertEquals(List.of(), BundleComponentStore.get("elesora:unresolved").orElseThrow());
        assertTrue(BundleComponentStore.get("elesora:missing").isEmpty());
        assertEquals(tag, BindingSavedData.load(tag, null).save(new CompoundTag(), null));
        tag.remove("bundle_components");
        assertThrows(IllegalArgumentException.class, () -> BindingSavedData.load(tag, null));
    }

    @Test
    void currentSnapshotWithoutTraitFieldIsRejected() {
        var id = ResourceLocation.parse("elesora:test");
        CompositionStore.put(id, List.of(new ElementCount(3, 2)));
        var data = new BindingSavedData();
        data.capture(42L, 123L);
        var tag = data.save(new CompoundTag(), null);
        tag.getList("compositions", Tag.TAG_COMPOUND).getCompound(0).remove("traits");
        assertThrows(RuntimeException.class, () -> BindingSavedData.load(tag, null));
    }

    @Test
    void emptyCurrentArchiveIsRejectedRatherThanRebuilt() {
        var tag = new CompoundTag();
        tag.putInt("schema", 32);
        tag.putLong("seed", 42L);
        tag.putLong("fingerprint", 123L);
        tag.put("compositions", new ListTag());
        assertThrows(IllegalArgumentException.class, () -> BindingSavedData.load(tag, null));
    }

    @Test
    void futureSchemaIsRejected() {
        var tag = new CompoundTag();
        tag.putInt("schema", 33);
        assertThrows(IllegalArgumentException.class, () -> BindingSavedData.load(tag, null));
    }
}
