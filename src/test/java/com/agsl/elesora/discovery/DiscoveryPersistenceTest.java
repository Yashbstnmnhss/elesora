package com.agsl.elesora.discovery;

import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.Compound;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscoveryPersistenceTest {
    @BeforeEach
    void setup() throws Exception {
        DiscoveryFixtures.loadMotifs();
    }

    @AfterEach
    void reset() {
        DiscoveryFixtures.resetMotifs();
    }

    @Test
    void roundTripsManualState() {
        Compound source = DiscoveryFixtures.compound(3,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0));
        Observation observation = Observation.of(source);
        Identification identification = Identifier.identify(observation.graph());

        DiscoverySavedData data = new DiscoverySavedData();
        data.adoptVersion(11L);
        data.record(observation, identification);

        CompoundTag tag = data.save(new CompoundTag(), null);
        DiscoverySavedData loaded = DiscoverySavedData.load(tag, null);

        assertEquals(11L, loaded.versionHash());
        assertTrue(loaded.ledger().knows(observation.identity()));
        assertEquals(identification,
                loaded.ledger().identificationOf(observation.identity()).orElseThrow());
        assertEquals("m1_bond_pair, m2_angle",
                ManualView.describe(loaded.ledger(), observation.identity()));
    }

    @Test
    void versionChangeDoesNotRetroactivelyRewriteDiscoveries() {
        Compound source = DiscoveryFixtures.compound(2, new Bond(0, 1, 1.0));
        Observation observation = Observation.of(source);
        Identification identification = Identifier.identify(observation.graph());

        DiscoverySavedData data = new DiscoverySavedData();
        data.adoptVersion(11L);
        data.record(observation, identification);
        DiscoverySavedData loaded = DiscoverySavedData.load(data.save(new CompoundTag(), null), null);

        loaded.adoptVersion(99L);

        assertEquals(99L, loaded.versionHash());
        assertTrue(loaded.ledger().knows(observation.identity()));
        assertEquals(identification,
                loaded.ledger().identificationOf(observation.identity()).orElseThrow());
        assertEquals("m1_bond_pair",
                ManualView.describe(loaded.ledger(), observation.identity()));
        assertFalse(ManualView.lines(loaded.ledger()).isEmpty());
    }

    @Test
    void taintedLabelsArePreservedVerbatim() {
        Compound source = DiscoveryFixtures.compound(2, new Bond(0, 1, 1.0));
        Observation observation = Observation.of(source);
        Identification manual = new Identification(java.util.List.of(
                new MotifLabel("elesora:player_label", "annotation")));

        DiscoverySavedData data = new DiscoverySavedData();
        data.record(observation, manual);
        DiscoverySavedData loaded = DiscoverySavedData.load(data.save(new CompoundTag(), null), null);

        assertEquals(manual,
                loaded.ledger().identificationOf(observation.identity()).orElseThrow());
        assertEquals("player_label",
                ManualView.describe(loaded.ledger(), observation.identity()));
    }
}
