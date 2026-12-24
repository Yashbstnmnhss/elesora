package com.agsl.elesora.materialize.liquid.world;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LiquidGeometryTest {
    @Test
    void freeAndWaterloggableGeometryAreIndependentOfWaterloggedValue() {
        double full = LiquidGeometry.fullVolume();
        assertEquals(full, LiquidGeometry.capacityFor(true, false, 0.3), 1.0e-12);
        assertEquals(full * 0.25, LiquidGeometry.capacityFor(false, true, 0.25), 1.0e-12);
        assertEquals(0.0, LiquidGeometry.capacityFor(false, false, 0.25), 1.0e-12);
    }

    @Test
    void voidFractionUsesShapeBoxes() {
        VoxelShape half = Shapes.box(0.0, 0.0, 0.0, 1.0, 0.5, 1.0);
        assertEquals(0.5, LiquidGeometry.voidFraction(half), 1.0e-9);
        assertEquals(1.0, LiquidGeometry.voidFraction(Shapes.empty()), 1.0e-9);
    }

    @Test
    void containedVoidBoundsUseShapeVoidSpan() {
        VoxelShape topSlab = Shapes.box(0.0, 0.5, 0.0, 1.0, 1.0, 1.0);
        VoxelShape bottomSlab = Shapes.box(0.0, 0.0, 0.0, 1.0, 0.5, 1.0);
        VoxelShape splitTopStairs = Shapes.or(
                Shapes.box(0.0, 0.5, 0.0, 0.5, 1.0, 1.0),
                Shapes.box(0.5, 0.5, 0.0, 1.0, 1.0, 1.0),
                Shapes.box(0.0, 0.0, 0.0, 0.5, 0.5, 1.0));
        assertEquals(0.0, LiquidGeometry.containedVoidBounds(topSlab)[0], 1.0e-9);
        assertEquals(0.5, LiquidGeometry.containedVoidBounds(topSlab)[1], 1.0e-9);
        assertEquals(0.5, LiquidGeometry.containedVoidBounds(bottomSlab)[0], 1.0e-9);
        assertEquals(1.0, LiquidGeometry.containedVoidBounds(bottomSlab)[1], 1.0e-9);
        assertEquals(0.0, LiquidGeometry.containedVoidBounds(splitTopStairs)[0], 1.0e-9);
        assertEquals(0.5, LiquidGeometry.containedVoidBounds(splitTopStairs)[1], 1.0e-9);
    }

    @Test
    void stairSolidBackFaceBlocksFlowBeforeWaterlogged() {
        VoxelShape stairsFacingEast = Shapes.or(
                Shapes.box(0.0, 0.0, 0.0, 1.0, 0.5, 1.0),
                Shapes.box(0.5, 0.5, 0.0, 1.0, 1.0, 1.0));
        assertEquals(0.0, LiquidGeometry.faceOpen(stairsFacingEast, Direction.EAST), 1.0e-9);
        assertEquals(0.5, LiquidGeometry.faceOpen(stairsFacingEast, Direction.WEST), 1.0e-9);
    }
}
