package com.agsl.elesora.presentation.text;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompositionBarTest {
    @Test
    void sharesAreDefensivelyCopied() {
        List<ElementShare> shares = new ArrayList<>();
        shares.add(new ElementShare("Xx", 1, 0xFFFFFF, 1.0, true));
        CompositionBar bar = new CompositionBar(shares);
        shares.add(new ElementShare("Yy", 1, 0xFFFFFF, 1.0, true));

        assertEquals(1, bar.shares().size());
        assertThrows(UnsupportedOperationException.class,
                () -> bar.shares().add(new ElementShare("Zz", 1, 0xFFFFFF, 1.0, true)));
    }

    @Test
    void unknownFlagFollowsShares() {
        assertFalse(new CompositionBar(List.of(
                new ElementShare("Xx", 1, 0xFFFFFF, 1.0, true))).unknown());
        assertTrue(new CompositionBar(List.of(
                new ElementShare("?", 1, 0xFFFFFF, 1.0, false))).unknown());
    }
}
