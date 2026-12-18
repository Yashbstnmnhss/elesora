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

    private static double[] faceAreas(WettedFaces faces, int layerCount, Direction face,
                                       double neighborHeight, List<AABB> neighbor) {
        double[] areas = new double[layerCount];
        faces.add(areas, face, neighborHeight, neighbor);
        return areas;
    }

    private static double[] singleFace(List<LiquidLayers.Layer> layers, List<AABB> solids,
                                       Direction face, double neighborHeight, List<AABB> neighbor) {
        return faceAreas(new WettedFaces(layers, solids), layers.size(), face, neighborHeight, neighbor);
    }

    private static void assertWithinContactArea(double[] areas, double[] bounds) {
        for (int i = 0; i < areas.length; i++) {
            assertTrue(areas[i] >= 0.0);
            assertTrue(areas[i] <= bounds[i] + 1e-9);
        }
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

    @Test
    void partialFillSideAreaMatchesSwappedNeighborAndHeight() {
        double[] lowEast = singleFace(List.of(layer(0.2)), List.of(), Direction.EAST, 0.35, List.of());
        double[] highWest = singleFace(List.of(layer(0.35)), List.of(), Direction.WEST, 0.2, List.of());
        assertArrayEquals(new double[]{0.2}, lowEast, 1e-12);
        assertArrayEquals(lowEast, highWest, 1e-12);
        assertWithinContactArea(lowEast, new double[]{0.2});
        double[] shallowEast = singleFace(List.of(layer(0.35)), List.of(), Direction.EAST, 0.1, List.of());
        double[] deepWest = singleFace(List.of(layer(0.35)), List.of(), Direction.WEST, 0.8, List.of());
        assertArrayEquals(new double[]{0.1}, shallowEast, 1e-12);
        assertArrayEquals(new double[]{0.35}, deepWest, 1e-12);
        assertWithinContactArea(shallowEast, new double[]{0.1});
        assertWithinContactArea(deepWest, new double[]{0.35});
    }

    @Test
    void adjacentHighAndLowSurfacesClipEachLayerAtSharedHeight() {
        var layers = List.of(layer(0.25), layer(0.25), layer(0.5));
        double[] atLowerBoundary = singleFace(layers, List.of(), Direction.EAST, 0.25, List.of());
        double[] atMiddleBoundary = singleFace(layers, List.of(), Direction.WEST, 0.5, List.of());
        double[] cuttingTopLayer = singleFace(layers, List.of(), Direction.NORTH, 0.6, List.of());
        double[] dryNeighbor = singleFace(layers, List.of(), Direction.SOUTH, 0.0, List.of());
        double[] fullNeighbor = singleFace(layers, List.of(), Direction.EAST, 1.0, List.of());
        assertArrayEquals(new double[]{0.25, 0.0, 0.0}, atLowerBoundary, 1e-12);
        assertArrayEquals(new double[]{0.25, 0.25, 0.0}, atMiddleBoundary, 1e-12);
        assertArrayEquals(new double[]{0.25, 0.25, 0.1}, cuttingTopLayer, 1e-12);
        assertArrayEquals(new double[]{0.0, 0.0, 0.0}, dryNeighbor, 1e-12);
        assertArrayEquals(new double[]{0.25, 0.25, 0.5}, fullNeighbor, 1e-12);
        assertWithinContactArea(cuttingTopLayer, new double[]{0.25, 0.25, 0.1});
    }

    @Test
    void oppositeSideContactsAccumulateAndCapPerLayer() {
        var faces = new WettedFaces(List.of(layer(0.5), layer(0.5)), List.of());
        double[] areas = new double[2];
        faces.add(areas, Direction.EAST, 0.75, List.of());
        assertArrayEquals(new double[]{0.5, 0.25}, areas, 1e-12);
        assertWithinContactArea(areas, new double[]{0.5, 0.5});
        faces.add(areas, Direction.WEST, 0.75, List.of());
        assertArrayEquals(new double[]{1.0, 0.5}, areas, 1e-12);
        assertWithinContactArea(areas, new double[]{1.0, 1.0});
        faces.add(areas, Direction.NORTH, 1.0, List.of());
        assertArrayEquals(new double[]{1.0, 1.0}, areas, 1e-12);
        faces.add(areas, Direction.SOUTH, 1.0, List.of());
        assertArrayEquals(new double[]{1.0, 1.0}, areas, 1e-12);
        assertWithinContactArea(areas, new double[]{1.0, 1.0});
    }

    @Test
    void horizontalFacesProjectTheirAxisAndMaskOnlyTouchedFaces() {
        var layers = List.of(layer(0.125));
        var southHalf = List.of(new AABB(0, 0, 0.5, 1, 1, 1));
        double[] north = singleFace(layers, southHalf, Direction.NORTH, 1.0, List.of());
        double[] east = singleFace(layers, southHalf, Direction.EAST, 1.0, List.of());
        double[] south = singleFace(layers, southHalf, Direction.SOUTH, 1.0, List.of());
        double[] west = singleFace(layers, southHalf, Direction.WEST, 1.0, List.of());
        assertArrayEquals(new double[]{0.25}, north, 1e-9);
        assertArrayEquals(new double[]{0.125}, east, 1e-9);
        assertArrayEquals(new double[]{0.0}, south, 1e-9);
        assertArrayEquals(new double[]{0.125}, west, 1e-9);
        assertWithinContactArea(north, new double[]{0.25});
        assertWithinContactArea(east, new double[]{0.125});
        assertWithinContactArea(south, new double[]{0.0});
        assertWithinContactArea(west, new double[]{0.125});
    }

    @Test
    void occlusionUsesBothMasksWithoutDoubleCountingAndRespectsBoundaries() {
        var here = List.of(new AABB(0.5, 0, 0, 1, 1, 0.5));
        var there = List.of(new AABB(0, 0, 0.25, 0.5, 1, 0.75));
        double[] overlapped = singleFace(List.of(layer(1)), here, Direction.EAST, 1.0, there);
        double[] swapped = singleFace(List.of(layer(1)),
                List.of(new AABB(0.5, 0, 0.25, 1, 1, 0.75)), Direction.EAST, 1.0,
                List.of(new AABB(0, 0, 0, 0.5, 1, 0.5)));
        double[] identical = singleFace(List.of(layer(1)),
                List.of(new AABB(0.5, 0, 0, 1, 1, 0.75)), Direction.EAST, 1.0,
                List.of(new AABB(0, 0, 0, 0.5, 1, 0.75)));
        double[] blocked = singleFace(List.of(layer(1)),
                List.of(new AABB(0, 0, 0, 1, 1, 1)), Direction.EAST, 1.0,
                List.of(new AABB(0, 0, 0, 1, 1, 1)));
        double[] touching = singleFace(List.of(layer(1)),
                List.of(new AABB(0.5, 0, 0, 1, 1, 0.5)), Direction.EAST, 1.0,
                List.of(new AABB(0, 0, 0.5, 0.5, 1, 1)));
        double[] separated = singleFace(List.of(layer(1)),
                List.of(new AABB(0.5, 0, 0, 1, 1, 0.25)), Direction.EAST, 1.0,
                List.of(new AABB(0, 0, 0.75, 0.5, 1, 1)));
        double[] interior = singleFace(List.of(layer(0.875)),
                List.of(new AABB(0.25, 0.25, 0.25, 0.75, 0.75, 0.75)), Direction.EAST, 1.0,
                List.of(new AABB(0.25, 0.25, 0.25, 0.75, 0.75, 0.75)));
        assertArrayEquals(new double[]{0.25}, overlapped, 1e-12);
        assertArrayEquals(overlapped, swapped, 1e-12);
        assertArrayEquals(new double[]{0.25}, identical, 1e-12);
        assertArrayEquals(new double[]{0.0}, blocked, 1e-12);
        assertArrayEquals(new double[]{0.0}, touching, 1e-12);
        assertArrayEquals(new double[]{0.5}, separated, 1e-12);
        assertArrayEquals(new double[]{1.0}, interior, 1e-9);
        assertWithinContactArea(overlapped, new double[]{1.0});
        assertWithinContactArea(blocked, new double[]{0.0});
        assertWithinContactArea(touching, new double[]{0.0});
        assertWithinContactArea(separated, new double[]{1.0});
    }

    @Test
    void swappedSidesAndDirectionsProduceMatchingAreas() {
        double[] east = singleFace(List.of(layer(1)),
                List.of(new AABB(0.75, 0, 0, 1, 1, 0.25)), Direction.EAST, 1.0,
                List.of(new AABB(0, 0, 0, 0.25, 1, 0.5)));
        double[] eastSwapped = singleFace(List.of(layer(1)),
                List.of(new AABB(0.75, 0, 0, 1, 1, 0.5)), Direction.EAST, 1.0,
                List.of(new AABB(0, 0, 0, 0.25, 1, 0.25)));
        double[] west = singleFace(List.of(layer(1)),
                List.of(new AABB(0, 0, 0, 0.25, 1, 0.25)), Direction.WEST, 1.0,
                List.of(new AABB(0.75, 0, 0, 1, 1, 0.5)));
        double[] westSwapped = singleFace(List.of(layer(1)),
                List.of(new AABB(0, 0, 0, 0.25, 1, 0.5)), Direction.WEST, 1.0,
                List.of(new AABB(0.75, 0, 0, 1, 1, 0.25)));
        assertArrayEquals(new double[]{0.5}, east, 1e-12);
        assertArrayEquals(east, eastSwapped, 1e-12);
        assertArrayEquals(east, west, 1e-12);
        assertArrayEquals(east, westSwapped, 1e-12);
        assertWithinContactArea(east, new double[]{1.0});
    }

    @Test
    void verticalContactRequiresSharedPlaneAndAppliesFaceMasks() {
        var full = new WettedFaces(List.of(layer(0.5), layer(0.5)), List.of());
        double[] shortNeighborDown = faceAreas(full, 2, Direction.DOWN, 1.0 - 1e-12, List.of());
        double[] exactNeighborDown = faceAreas(full, 2, Direction.DOWN, 1.0, List.of());
        double[] tinyNeighborUp = faceAreas(full, 2, Direction.UP, 1e-12, List.of());
        assertArrayEquals(new double[]{0.0, 0.0}, shortNeighborDown, 1e-12);
        assertArrayEquals(new double[]{1.0, 0.0}, exactNeighborDown, 1e-12);
        assertArrayEquals(new double[]{0.0, 1.0}, tinyNeighborUp, 1e-12);
        assertWithinContactArea(shortNeighborDown, new double[]{0.0, 0.0});
        assertWithinContactArea(exactNeighborDown, new double[]{1.0, 0.0});
        assertWithinContactArea(tinyNeighborUp, new double[]{0.0, 1.0});
        var partial = new WettedFaces(List.of(layer(0.25), layer(0.5)), List.of());
        double[] partialUp = faceAreas(partial, 2, Direction.UP, 1.0, List.of());
        double[] partialDown = faceAreas(partial, 2, Direction.DOWN, 1.0, List.of());
        assertArrayEquals(new double[]{0.0, 0.0}, partialUp, 1e-12);
        assertArrayEquals(new double[]{1.0, 0.0}, partialDown, 1e-12);
        assertWithinContactArea(partialUp, new double[]{0.0, 0.0});
        assertWithinContactArea(partialDown, new double[]{1.0, 0.0});
        var topSolid = List.of(new AABB(0, 0.5, 0, 1, 1, 0.5));
        double[] topWet = singleFace(List.of(layer(0.75)), topSolid, Direction.UP, 1.0, List.of());
        double[] topBelowBoundary = singleFace(List.of(layer(0.74)), topSolid, Direction.UP, 1.0, List.of());
        assertArrayEquals(new double[]{0.5}, topWet, 1e-9);
        assertArrayEquals(new double[]{0.0}, topBelowBoundary, 1e-9);
        assertWithinContactArea(topWet, new double[]{0.5});
        assertWithinContactArea(topBelowBoundary, new double[]{0.0});
        var bottomSolid = List.of(new AABB(0, 0, 0, 0.5, 0.5, 1));
        double[] bottomWet = singleFace(List.of(layer(0.25)), bottomSolid, Direction.DOWN, 1.0, List.of());
        double[] bottomNeighborShort = singleFace(List.of(layer(0.25)), bottomSolid, Direction.DOWN, 0.999, List.of());
        assertArrayEquals(new double[]{0.5}, bottomWet, 1e-9);
        assertArrayEquals(new double[]{0.0}, bottomNeighborShort, 1e-9);
        assertWithinContactArea(bottomWet, new double[]{0.5});
        assertWithinContactArea(bottomNeighborShort, new double[]{0.0});
        var interior = List.of(new AABB(0.25, 0.25, 0.25, 0.75, 0.75, 0.75));
        double[] interiorUp = singleFace(List.of(layer(0.875)), interior, Direction.UP, 1.0, List.of());
        double[] interiorDown = singleFace(List.of(layer(0.125)), interior, Direction.DOWN, 1.0, List.of());
        assertArrayEquals(new double[]{1.0}, interiorUp, 1e-9);
        assertArrayEquals(new double[]{1.0}, interiorDown, 1e-9);
        assertWithinContactArea(interiorUp, new double[]{1.0});
        assertWithinContactArea(interiorDown, new double[]{1.0});
    }
}
