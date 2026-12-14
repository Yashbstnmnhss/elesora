package com.agsl.elesora.presentation.client;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidFieldComplementsTest {
    @Test
    void slabVoidIsTheUpperHalf() {
        List<AABB> boxes = LiquidFieldRenderer.complement(Shapes.box(0.0, 0.0, 0.0, 1.0, 0.5, 1.0));
        double volume = 0.0;
        for (AABB box : boxes) {
            volume += (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
        }
        assertEquals(0.5, volume, 0.02);
        for (AABB box : boxes) {
            assertTrue(box.minY >= 0.49, "void must start at the slab top: " + box);
        }
    }

    @Test
    void fullCubeHasNoVoid() {
        assertTrue(LiquidFieldRenderer.complement(Shapes.block()).isEmpty());
    }

    @Test
    void cornerPostLeavesMostOfTheBlockFree() {
        VoxelShape post = Shapes.box(0.4, 0.0, 0.4, 0.6, 1.0, 0.6);
        double volume = 0.0;
        for (AABB box : LiquidFieldRenderer.complement(post)) {
            volume += (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
        }
        assertEquals(0.96, volume, 0.03);
    }
}
