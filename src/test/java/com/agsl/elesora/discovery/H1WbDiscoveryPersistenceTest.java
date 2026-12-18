package com.agsl.elesora.discovery;

import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.StructureHash;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbDiscoveryPersistenceTest {
    @BeforeEach
    void setup() throws Exception {
        DiscoveryFixtures.loadMotifs();
    }

    @AfterEach
    void reset() {
        DiscoveryFixtures.resetMotifs();
    }

    private static Compound variantCompound(List<ElementCount> counts, Bond... bonds) {
        List<Atom> atoms = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            atoms.add(DiscoveryFixtures.atom(i));
        }
        MoleculeGraph graph = new MoleculeGraph(atoms, List.of(bonds));
        long hash = StructureHash.hash(graph);
        return new Compound("key@" + hash, "H3X", counts, graph, hash,
                0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.0);
    }

    private static CompoundTag findEntry(CompoundTag tag, long hash) {
        ListTag entries = tag.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            if (entry.getCompound("id").getLong("hash") == hash) {
                return entry;
            }
        }
        throw new AssertionError("missing entry for hash " + hash);
    }

    @Test
    void saveAndReloadPreservesLedgerVersionIdentityAndLabels() {
        List<ElementCount> counts = List.of(
                new ElementCount(3, 4, 1),
                new ElementCount(7, 0, 2));
        Compound chain = variantCompound(counts, new Bond(0, 1, 1.0), new Bond(1, 2, 1.0));
        Observation first = Observation.of(chain);
        Identification firstId = Identifier.identify(first.graph());
        Compound ring = DiscoveryFixtures.compound(4,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                new Bond(2, 3, 1.0), new Bond(3, 0, 1.0));
        Observation second = Observation.of(ring);
        Identification secondId = Identifier.identify(second.graph());

        DiscoverySavedData data = new DiscoverySavedData();
        data.adoptVersion(42L);
        data.record(first, firstId);
        data.record(second, secondId);
        List<CompoundIdentity> idsBefore = data.ledger().ids();
        List<String> linesBefore = ManualView.lines(data.ledger());

        CompoundTag tag = data.save(new CompoundTag(), null);
        assertEquals(Set.of("schema", "version", "entries"), tag.getAllKeys());
        assertEquals(1, tag.getInt("schema"));
        assertEquals(42L, tag.getLong("version"));
        ListTag entries = tag.getList("entries", Tag.TAG_COMPOUND);
        assertEquals(2, entries.size());

        CompoundTag firstEntry = findEntry(tag, first.identity().structureHash());
        assertEquals(Set.of("id", "labels"), firstEntry.getAllKeys());
        CompoundTag firstNbtId = firstEntry.getCompound("id");
        assertEquals(Set.of("hash", "counts"), firstNbtId.getAllKeys());
        assertEquals(first.identity().structureHash(), firstNbtId.getLong("hash"));
        ListTag firstCounts = firstNbtId.getList("counts", Tag.TAG_COMPOUND);
        assertEquals(2, firstCounts.size());
        CompoundTag variantCount = firstCounts.getCompound(0);
        assertEquals(3, variantCount.getInt("element"));
        assertEquals(4, variantCount.getInt("variant"));
        assertEquals(1, variantCount.getInt("count"));
        CompoundTag mainCount = firstCounts.getCompound(1);
        assertEquals(7, mainCount.getInt("element"));
        assertEquals(0, mainCount.getInt("variant"));
        assertEquals(2, mainCount.getInt("count"));
        ListTag firstLabels = firstEntry.getList("labels", Tag.TAG_COMPOUND);
        assertEquals(firstId.labels().size(), firstLabels.size());
        for (int i = 0; i < firstId.labels().size(); i++) {
            CompoundTag label = firstLabels.getCompound(i);
            assertEquals(Set.of("id", "kind"), label.getAllKeys());
            assertEquals(firstId.labels().get(i).id(), label.getString("id"));
            assertEquals(firstId.labels().get(i).kind(), label.getString("kind"));
        }

        DiscoverySavedData loaded = DiscoverySavedData.load(tag, null);
        assertEquals(42L, loaded.versionHash());
        assertEquals(2, loaded.ledger().size());
        assertEquals(idsBefore, loaded.ledger().ids());
        assertEquals(firstId, loaded.ledger().identificationOf(first.identity()).orElseThrow());
        assertEquals(secondId, loaded.ledger().identificationOf(second.identity()).orElseThrow());
        assertEquals(linesBefore, ManualView.lines(loaded.ledger()));
        for (CompoundIdentity identity : idsBefore) {
            assertEquals(ManualView.describe(data.ledger(), identity),
                    ManualView.describe(loaded.ledger(), identity));
        }

        loaded.adoptVersion(99L);
        DiscoverySavedData reloaded = DiscoverySavedData.load(
                loaded.save(new CompoundTag(), null), null);
        assertEquals(99L, reloaded.versionHash());
        assertEquals(idsBefore, reloaded.ledger().ids());
        assertEquals(linesBefore, ManualView.lines(reloaded.ledger()));
    }

    @Test
    void unknownIdentityStaysUnknownAndIsNotInventedAcrossReload() {
        Compound known = DiscoveryFixtures.compound(3,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0));
        Observation observation = Observation.of(known);
        Identification identification = Identifier.identify(observation.graph());
        DiscoverySavedData data = new DiscoverySavedData();
        data.adoptVersion(42L);
        data.record(observation, identification);
        DiscoverySavedData loaded = DiscoverySavedData.load(
                data.save(new CompoundTag(), null), null);

        Compound unknownSameComposition = DiscoveryFixtures.compound(3,
                new Bond(0, 1, 1.0), new Bond(0, 2, 1.0));
        CompoundIdentity unknown = CompoundIdentity.of(unknownSameComposition);
        assertEquals(observation.identity().composition(), unknown.composition());
        assertNotEquals(observation.identity(), unknown);
        CompoundIdentity unknownOtherComposition = new CompoundIdentity(
                List.of(new ElementCount(9, 2, 7)), 123456L);

        for (CompoundIdentity candidate : List.of(unknown, unknownOtherComposition)) {
            assertFalse(loaded.ledger().knows(candidate));
            assertTrue(loaded.ledger().identificationOf(candidate).isEmpty());
            String display = ManualView.describe(loaded.ledger(), candidate);
            assertEquals(ManualView.UNKNOWN, display);
            assertTrue(display.chars().noneMatch(Character::isLetterOrDigit));
            assertFalse(display.contains("H3X"));
            assertFalse(display.contains("key@"));
            assertFalse(display.contains("formula"));
            assertFalse(display.contains("mass"));
            assertFalse(display.contains("energy"));
        }
        assertEquals(1, loaded.ledger().size());
        assertEquals(List.of(observation.identity()), loaded.ledger().ids());
        assertFalse(loaded.ledger().entries().containsKey(unknown));
        assertEquals(List.of("m1_bond_pair, m2_angle"), ManualView.lines(loaded.ledger()));

        DiscoverySavedData reloaded = DiscoverySavedData.load(
                loaded.save(new CompoundTag(), null), null);
        assertEquals(1, reloaded.ledger().size());
        assertFalse(reloaded.ledger().knows(unknown));
        assertFalse(reloaded.ledger().knows(unknownOtherComposition));
        assertEquals(ManualView.UNKNOWN, ManualView.describe(reloaded.ledger(), unknown));
        assertEquals(List.of(observation.identity()), reloaded.ledger().ids());
    }

    @Test
    void unmatchedSubstanceRecordsNoInventedLabelsAndDegradesToUnknown() {
        Compound unlabelled = DiscoveryFixtures.compound(1);
        Observation observation = Observation.of(unlabelled);
        Identification identification = Identifier.identify(observation.graph());
        assertTrue(identification.isEmpty());

        DiscoverySavedData data = new DiscoverySavedData();
        data.adoptVersion(42L);
        data.record(observation, identification);
        assertTrue(data.ledger().knows(observation.identity()));
        assertEquals(ManualView.UNKNOWN,
                ManualView.describe(data.ledger(), observation.identity()));

        CompoundTag tag = data.save(new CompoundTag(), null);
        ListTag entries = tag.getList("entries", Tag.TAG_COMPOUND);
        assertEquals(1, entries.size());
        assertEquals(0, entries.getCompound(0).getList("labels", Tag.TAG_COMPOUND).size());

        DiscoverySavedData loaded = DiscoverySavedData.load(tag, null);
        assertTrue(loaded.ledger().knows(observation.identity()));
        assertTrue(loaded.ledger().identificationOf(observation.identity())
                .orElseThrow().isEmpty());
        assertEquals(ManualView.UNKNOWN,
                ManualView.describe(loaded.ledger(), observation.identity()));
        assertEquals(List.of(ManualView.UNKNOWN), ManualView.lines(loaded.ledger()));
        assertEquals(List.of(observation.identity()), loaded.ledger().ids());
        CompoundIdentity absent = new CompoundIdentity(
                List.of(new ElementCount(3, 0, 1)), 0L);
        assertNotEquals(observation.identity(), absent);
        assertFalse(loaded.ledger().knows(absent));
        assertEquals(ManualView.UNKNOWN, ManualView.describe(loaded.ledger(), absent));
    }
}
