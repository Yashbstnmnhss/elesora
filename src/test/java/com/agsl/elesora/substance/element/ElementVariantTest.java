package com.agsl.elesora.substance.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.Test;

class ElementVariantTest {
    @Test
    void defaultsAreMainVariant() {
        Element base = new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5,
                java.util.List.of("hard"), false);
        assertEquals(0, base.coreCount());
        assertEquals(1.0, base.abundance(), 1.0e-9);
        assertTrue(base.stable());
    }

    @Test
    void variantFieldsRoundTrip() {
        Element base = new Element(3, 2, 4, "Y", "y", 3, 4, 6, 2, 7,
                java.util.List.of("toxic"), true);
        Element rare = base.withVariant(9, 0.12, false);
        assertEquals(9, rare.coreCount());
        assertEquals(0.12, rare.abundance(), 1.0e-9);
        assertTrue(!rare.stable());
        var json = Element.CODEC.encodeStart(JsonOps.INSTANCE, rare).result().orElseThrow();
        Element decoded = Element.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals(rare, decoded);
    }
}
