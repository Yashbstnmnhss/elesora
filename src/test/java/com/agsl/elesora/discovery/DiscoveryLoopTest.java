package com.agsl.elesora.discovery;

import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.Compound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscoveryLoopTest {
    @BeforeEach
    void setup() throws Exception {
        DiscoveryFixtures.loadMotifs();
    }

    @AfterEach
    void reset() {
        DiscoveryFixtures.resetMotifs();
    }

    @Test
    void observeIdentifyManualLoop() {
        Compound source = DiscoveryFixtures.compound(2, new Bond(0, 1, 1.0));
        Observation observation = Observation.of(source);

        assertEquals(CompoundIdentity.of(source), observation.identity());
        assertEquals(source.graph(), observation.graph());
        assertEquals(2.0, observation.readouts().get("atoms"));

        Identification identification = Identifier.identify(observation.graph());
        assertTrue(identification.has("elesora:m1_bond_pair"));
        assertEquals("bond_pair", identification.labels().get(0).kind());

        DiscoveryLedger ledger = new DiscoveryLedger(11L);
        assertEquals("?", ManualView.describe(ledger, observation.identity()));
        assertTrue(ManualView.lines(ledger).isEmpty());

        ledger.record(observation.identity(), identification);
        assertTrue(ledger.knows(observation.identity()));
        assertEquals("m1_bond_pair", ManualView.describe(ledger, observation.identity()));
        assertEquals(List.of("m1_bond_pair"), ManualView.lines(ledger));
    }

    @Test
    void unknownNeverLeaksConcreteNameOrSymbol() {
        Compound source = DiscoveryFixtures.compound(2, new Bond(0, 1, 1.0));
        CompoundIdentity identity = CompoundIdentity.of(source);
        DiscoveryLedger ledger = new DiscoveryLedger(11L);

        String display = ManualView.describe(ledger, identity);
        assertEquals("?", display);
        assertFalse(display.contains("3"));
        assertFalse(display.matches(".*[A-Za-z0-9].*"));
    }

    @Test
    void motifLabellingIsOrderedAndDerived() {
        Identification m1 = Identifier.identify(DiscoveryFixtures.compound(2,
                new Bond(0, 1, 1.0)).graph());
        assertEquals(List.of("m1_bond_pair"), m1.labels().stream().map(MotifLabel::display).toList());

        Identification m2 = Identifier.identify(DiscoveryFixtures.compound(3,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0)).graph());
        assertTrue(m2.has("elesora:m1_bond_pair"));
        assertTrue(m2.has("elesora:m2_angle"));

        Identification m3 = Identifier.identify(DiscoveryFixtures.compound(4,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                new Bond(2, 3, 1.0), new Bond(3, 0, 1.0)).graph());
        assertTrue(m3.has("elesora:m3_ring4"));

        Identification m4 = Identifier.identify(DiscoveryFixtures.compound(5,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                new Bond(2, 3, 1.0), new Bond(0, 3, 1.0),
                new Bond(0, 4, 1.0)).graph());
        assertTrue(m4.has("elesora:m4_composite"));
        assertEquals(List.of("m1_bond_pair", "m2_angle", "m3_ring4", "m4_composite"),
                m4.labels().stream().map(MotifLabel::display).toList());

        assertEquals(m4, Identifier.identify(DiscoveryFixtures.compound(5,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0),
                new Bond(2, 3, 1.0), new Bond(0, 3, 1.0),
                new Bond(0, 4, 1.0)).graph()));
    }

    @Test
    void identityIsCompositionAndStructureHashOnly() {
        Compound chain = DiscoveryFixtures.compound(3,
                new Bond(0, 1, 1.0), new Bond(1, 2, 1.0));
        Compound angle = DiscoveryFixtures.compound(3,
                new Bond(0, 1, 1.0), new Bond(0, 2, 1.0));

        assertEquals(chain.composition(), angle.composition());
        assertFalse(chain.structureHash() == angle.structureHash());
        assertFalse(CompoundIdentity.of(chain).equals(CompoundIdentity.of(angle)));
    }

    @Test
    void readOnlyViewsAreImmutable() {
        Compound source = DiscoveryFixtures.compound(2, new Bond(0, 1, 1.0));
        Observation observation = Observation.of(source);
        Identification identification = Identifier.identify(observation.graph());
        DiscoveryLedger ledger = new DiscoveryLedger(11L);
        ledger.record(observation.identity(), identification);

        assertThrows(UnsupportedOperationException.class,
                () -> identification.labels().add(new MotifLabel("x", "y")));
        assertThrows(UnsupportedOperationException.class,
                () -> observation.readouts().put("x", 1.0));
        assertThrows(UnsupportedOperationException.class,
                () -> ledger.entries().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> ManualView.lines(ledger).add("x"));
    }
}
