package com.agsl.elesora.presentation.client;

import com.agsl.elesora.presentation.text.ElementShare;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementSharesTest {
    private static final ElementTable TABLE =
            ElementTableGenerator.generate(31L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);

    @Test
    void fractionsFollowAtomCounts() {
        List<ElementShare> shares = ElementShares.of(TABLE, List.of(
                new ElementCount(0, 1), new ElementCount(1, 2)));

        assertEquals(2, shares.size());
        assertEquals(TABLE.at(0).symbol(), shares.get(0).symbol());
        assertEquals(TABLE.at(1).symbol(), shares.get(1).symbol());
        assertEquals(1.0 / 3.0, shares.get(0).fraction(), 0.000001);
        assertEquals(2.0 / 3.0, shares.get(1).fraction(), 0.000001);
        assertEquals(1.0, shares.get(0).fraction() + shares.get(1).fraction(), 0.000001);
        assertTrue(shares.stream().allMatch(ElementShare::known));
        assertFalse(shares.get(0).color() == 0);
    }

    @Test
    void outOfRangeElementStaysUnknown() {
        List<ElementShare> shares = ElementShares.of(TABLE, List.of(
                new ElementCount(0, 1), new ElementCount(TABLE.elements().size() + 5, 1)));

        assertEquals(2, shares.size());
        assertFalse(shares.get(1).known());
        assertEquals("?", shares.get(1).symbol());
        assertEquals(0.5, shares.get(1).fraction(), 0.000001);
    }

    @Test
    void emptyOrInvalidInputYieldsNoShares() {
        assertTrue(ElementShares.of(TABLE, List.of()).isEmpty());
        assertTrue(ElementShares.of(null, List.of(new ElementCount(0, 1))).isEmpty());
        assertTrue(ElementShares.of(TABLE, List.of(new ElementCount(0, 0))).isEmpty());
    }
}
