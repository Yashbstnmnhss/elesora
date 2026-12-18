package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class R06IdentityFixtureTest {
    private static final List<ElementCount> XY2 = List.of(
            new ElementCount(0, 0, 1), new ElementCount(1, 0, 2));
    private static final CompositionData ISOMER_A = new CompositionData("XY2",
            new SpeciesIdentity(XY2, Optional.of(101L)));
    private static final CompositionData ISOMER_B = new CompositionData("XY2",
            new SpeciesIdentity(XY2, Optional.of(202L)));
    private static final CompositionData RENAMED = new CompositionData("RENAMED",
            new SpeciesIdentity(XY2, Optional.of(101L)));
    private static final CompositionData UNKNOWN = new CompositionData("X2",
            List.of(new ElementCount(0, 0, 2)));
    private static final CompositionData KNOWN_ZERO = new CompositionData("X2Z",
            new SpeciesIdentity(List.of(new ElementCount(0, 1, 2)), Optional.of(0L)));

    private static ContentCell fixture() {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.merge(ISOMER_A, 1.25, Double::sum);
        moles.merge(RENAMED, 0.75, Double::sum);
        moles.merge(ISOMER_B, 0.5, Double::sum);
        moles.merge(UNKNOWN, 1.0, Double::sum);
        moles.merge(KNOWN_ZERO, 0.001, Double::sum);
        return new ContentCell(0.5, moles, 300.0);
    }

    @Test
    void sameFormulaIsomersStayTwoSpecies() {
        assertNotEquals(ISOMER_A, ISOMER_B);
        assertEquals(ISOMER_A.formula(), ISOMER_B.formula());
        assertEquals(ISOMER_A.counts(), ISOMER_B.counts());
        ContentCell cell = ContentCell.fromEntries(0.5, List.of(
                new ContentCell.Entry(ISOMER_A, 1.0),
                new ContentCell.Entry(ISOMER_B, 2.0)), 300.0);
        assertEquals(2, cell.moles().size());
        assertEquals(1.0, cell.moles().get(ISOMER_A), 1.0e-12);
        assertEquals(2.0, cell.moles().get(ISOMER_B), 1.0e-12);
    }

    @Test
    void renamingDoesNotAddASpecies() {
        assertEquals(ISOMER_A, RENAMED);
        assertEquals(ISOMER_A.canonicalKey(), RENAMED.canonicalKey());
        assertNotEquals(ISOMER_A.formula(), RENAMED.formula());
        ContentCell cell = fixture();
        assertEquals(4, cell.moles().size());
        assertEquals(2.0, cell.moles().get(ISOMER_A), 1.0e-12);
    }

    @Test
    void unknownNeverMasqueradesAsKnownZero() {
        assertNotEquals(UNKNOWN, KNOWN_ZERO);
        assertNotEquals(UNKNOWN.canonicalKey(), KNOWN_ZERO.canonicalKey());
        ContentCell cell = fixture();
        assertEquals(1.0, cell.moles().get(UNKNOWN), 1.0e-12);
        assertEquals(0.001, cell.moles().get(KNOWN_ZERO), 1.0e-12);
        assertEquals(4.5, cell.atomMoles().get(new ElementVariantKey(0, 0)), 1.0e-12);
        assertEquals(0.002, cell.atomMoles().get(new ElementVariantKey(0, 1)), 1.0e-12);
    }

    @Test
    void mixtureIsNotPreciseInventory() {
        ContentCell cell = fixture();
        double trace = cell.atomMoles().get(new ElementVariantKey(0, 1));
        assertEquals(0.002, trace, 1.0e-12);
        boolean rounded = cell.mixture().stream().anyMatch(count ->
                count.elementIndex() == 0 && count.variantId() == 1 && count.count() >= 1);
        assertTrue(rounded, "trace atom moles must not be read back from the integer mixture view");
    }

    @Test
    void fixtureRecordsPerSpeciesAndPerVariantMoles() {
        ContentCell cell = fixture();
        assertEquals(4, cell.moles().size());
        assertEquals(2.0, cell.moles().get(ISOMER_A), 1.0e-12);
        assertEquals(0.5, cell.moles().get(ISOMER_B), 1.0e-12);
        assertEquals(1.0, cell.moles().get(UNKNOWN), 1.0e-12);
        assertEquals(0.001, cell.moles().get(KNOWN_ZERO), 1.0e-12);
        Map<ElementVariantKey, Double> atoms = cell.atomMoles();
        assertEquals(4.5, atoms.get(new ElementVariantKey(0, 0)), 1.0e-12);
        assertEquals(5.0, atoms.get(new ElementVariantKey(1, 0)), 1.0e-12);
        assertEquals(0.002, atoms.get(new ElementVariantKey(0, 1)), 1.0e-12);
    }
}
