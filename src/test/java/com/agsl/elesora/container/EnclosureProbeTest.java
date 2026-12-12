package com.agsl.elesora.container;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

class EnclosureProbeTest {
    @Test
    void sealedRoomIsNotLeaking() {
        EnclosureScanner.Probe probe = EnclosureScanner.probe(
                pos -> Math.abs(pos.getX()) == 2 || Math.abs(pos.getY()) == 2
                        || Math.abs(pos.getZ()) == 2,
                BlockPos.ZERO, 512, 12);
        assertTrue(probe.enclosure().sealed());
        assertFalse(probe.leak());
        assertFalse(probe.truncated());
    }

    @Test
    void openSpaceLeaks() {
        EnclosureScanner.Probe probe = EnclosureScanner.probe(pos -> false,
                BlockPos.ZERO, 4096, 2);
        assertFalse(probe.enclosure().sealed());
        assertTrue(probe.leak());
    }

    @Test
    void oversizedSystemIsTruncatedNotLeaking() {
        EnclosureScanner.Probe probe = EnclosureScanner.probe(pos -> false,
                BlockPos.ZERO, 5, 1000);
        assertFalse(probe.enclosure().sealed());
        assertTrue(probe.truncated());
        assertFalse(probe.leak());
    }
}
