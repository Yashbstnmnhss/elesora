package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TransportGeometryTest {
    private static final CompositionData A = new CompositionData("A", List.of(new ElementCount(0, 1)));
    private static final CompositionData B = new CompositionData("B", List.of(new ElementCount(0, 1, 1)));

    private static LiquidLayers.Layer layer(double volume) {
        return new LiquidLayers.Layer(List.of(A), Map.of(A, 1.0), 1.0, volume, 1.0);
    }

    @Test
    void verticalContactsRequireSharedSurfaceAndOnlyReachOuterLayer() {
        var full = new WettedFaces(List.of(layer(0.25), layer(0.75)), List.of());
        double[] areas = new double[2];
        full.add(areas, Direction.DOWN, 0.75, List.of());
        assertArrayEquals(new double[]{0, 0}, areas, 1e-10);
        full.add(areas, Direction.DOWN, 1, List.of());
        assertArrayEquals(new double[]{1, 0}, areas, 1e-10);
        full.add(areas, Direction.UP, 0.5, List.of());
        assertArrayEquals(new double[]{1, 1}, areas, 1e-10);
        var shallow = new WettedFaces(List.of(layer(0.25)), List.of());
        double[] dry = new double[1];
        shallow.add(dry, Direction.UP, 1, List.of());
        assertEquals(0, dry[0]);
    }

    @Test
    void sideAreaAccountsForHeightAndBothSolidMasks() {
        var slab = new AABB(0, 0, 0, 1, 0.5, 1);
        var faces = new WettedFaces(List.of(layer(0.125), layer(0.25)), List.of(slab));
        var mask = new AABB(0, 0, 0, 1, 1, 0.5);
        double[] area = new double[2];
        faces.add(area, Direction.EAST, 0.75, List.of(mask));
        assertArrayEquals(new double[]{0.0625, 0.0625}, area, 1e-10);
        faces.add(area, Direction.WEST, 1, List.of());
        assertArrayEquals(new double[]{0.1875, 0.3125}, area, 1e-10);
        faces.add(area, Direction.DOWN, 1, List.of());
        assertArrayEquals(new double[]{0.1875, 0.3125}, area, 1e-10);
    }

    @Test
    void capacityLimitsEveryComponentTogetherAndRejectsUnrepresentableCredit() {
        var source = new ContentCell(1, Map.of(A, 2.0, B, 1e-12), 320);
        var target = ContentCell.of(A, 1, 0.5);
        var result = LiquidTransfer.plan(null, source, target, 1, 0.75);
        assertNotNull(result);
        assertEquals(0.75, result.target().volume());
        assertEquals(0.75, result.source().volume());
        assertEquals(1.5, result.target().moles().get(A));
        assertEquals(2.5e-13, result.target().moles().get(B), 1e-24);
        assertEquals(7.5e-13, result.source().moles().get(B), 1e-24);
        assertNull(LiquidTransfer.plan(null, source, target, 1, 0.5));
        assertNull(LiquidTransfer.plan(null, source, ContentCell.of(A, 1e30, 0.5), 1, 1));
        assertNull(LiquidTransfer.plan(null, source, target, Double.NaN, 1));
    }
}
