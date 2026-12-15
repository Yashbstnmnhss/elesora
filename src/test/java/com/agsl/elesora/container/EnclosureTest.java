package com.agsl.elesora.container;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class EnclosureTest {
    @Test
    void geometryKeyUsesOriginBoundingBoxAndCellSize() {
        Enclosure first = new Enclosure(true, 8, 8, List.of(),
                new BlockPos(1, 2, 3), new BlockPos(2, 3, 4), List.of());
        Enclosure same = new Enclosure(false, 8, 8, List.of(),
                new BlockPos(1, 2, 3), new BlockPos(2, 3, 4), List.of());
        Enclosure shifted = new Enclosure(true, 8, 8, List.of(),
                new BlockPos(2, 2, 3), new BlockPos(3, 3, 4), List.of());
        Enclosure wider = new Enclosure(true, 8, 8, List.of(),
                new BlockPos(1, 2, 3), new BlockPos(3, 3, 4), List.of());
        assertEquals(first.geometryKey(), same.geometryKey());
        assertNotEquals(first.geometryKey(), shifted.geometryKey());
        assertNotEquals(first.geometryKey(), wider.geometryKey());
        assertNotEquals(first.geometryKey(), first.geometryKey(0.5));
    }
}
