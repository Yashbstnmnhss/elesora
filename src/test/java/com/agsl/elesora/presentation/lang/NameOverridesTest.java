package com.agsl.elesora.presentation.lang;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NameOverridesTest {
    @Test
    void versionAndOverridesSurviveSerialization() {
        NameOverrides state = NameOverrides.EMPTY.withVersion(11L).put("motif:m1", "chosen");

        Tag encoded = NameOverrides.CODEC.encodeStart(NbtOps.INSTANCE, state).result().orElseThrow();
        NameOverrides decoded = NameOverrides.CODEC.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();

        assertEquals(11L, decoded.version());
        assertEquals("chosen", decoded.name("motif:m1"));
        assertFalse(decoded.mismatch(11L));
        assertTrue(decoded.mismatch(12L));
    }

    @Test
    void onlyPlayerOverridesAreStored() {
        NameOverrides empty = NameOverrides.EMPTY.withVersion(4L);

        assertNull(empty.name("element:0"));
        assertEquals(4L, empty.version());
        assertEquals(empty, NameOverrides.EMPTY.withVersion(4L));
    }

    @Test
    void clearingAnOverrideRemovesOnlyThatKey() {
        NameOverrides state = NameOverrides.EMPTY.withVersion(3L)
                .put("element:0", "alpha")
                .put("motif:m1", "beta");

        assertEquals("alpha", state.remove("motif:m1").name("element:0"));
        assertNull(state.remove("motif:m1").name("motif:m1"));
        assertEquals("beta", state.name("motif:m1"));
    }
}
