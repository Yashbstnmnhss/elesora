package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidFlowSystemTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false)));
    }

    private static FluidContent volumeContent(ElementTable table, double volume) {
        CompositionData species = new CompositionData("W", List.of(new ElementCount(0, 1)));
        return FluidContent.of(species, volume / VolumeModel.molarVolume(table, species), 300.0);
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void lateralNeighborsEqualizeHalfwayPerStep() {
        ElementTable table = table();
        BlockPos left = new BlockPos(0, 64, 0);
        BlockPos right = new BlockPos(1, 64, 0);
        Map<BlockPos, FluidContent> initial = Map.of(left, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos -> pos.equals(left) || pos.equals(right) ? 1.0 : 0.0;
        Map<BlockPos, FluidContent> result = LiquidFlowSystem.step(table, initial, geometry);
        assertEquals(0.5, VolumeModel.volume(table, result.getOrDefault(left, FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.5, VolumeModel.volume(table, result.getOrDefault(right, FluidContent.EMPTY)), 1.0e-9);
    }

    @Test
    void twoSourcesSettleIntoEmptyReceiverWithoutOscillation() {
        ElementTable table = table();
        BlockPos left = new BlockPos(0, 64, 0);
        BlockPos receiver = new BlockPos(1, 64, 0);
        BlockPos right = new BlockPos(2, 64, 0);
        Map<BlockPos, FluidContent> state = Map.of(
                left, volumeContent(table, 1.0),
                right, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos -> pos.getY() == 64
                && pos.getX() >= 0 && pos.getX() <= 2 && pos.getZ() == 0 ? 1.0 : 0.0;
        for (int tick = 0; tick < 300; tick++) {
            state = LiquidFlowSystem.step(table, state, geometry);
        }
        double leftVolume = VolumeModel.volume(table, state.getOrDefault(left, FluidContent.EMPTY));
        double receiverVolume = VolumeModel.volume(table, state.getOrDefault(receiver, FluidContent.EMPTY));
        double rightVolume = VolumeModel.volume(table, state.getOrDefault(right, FluidContent.EMPTY));
        assertEquals(2.0, leftVolume + receiverVolume + rightVolume, 1.0e-6);
        assertEquals(2.0 / 3.0, leftVolume, 1.0e-5);
        assertEquals(2.0 / 3.0, receiverVolume, 1.0e-5);
        assertEquals(2.0 / 3.0, rightVolume, 1.0e-5);
        Map<BlockPos, FluidContent> again = LiquidFlowSystem.step(table, state, geometry);
        assertEquals(receiverVolume,
                VolumeModel.volume(table, again.getOrDefault(receiver, FluidContent.EMPTY)), 1.0e-5);
    }

    @Test
    void dualSourceIntoCapacityLimitedTargetEqualizesHeadWithoutOverfill() {
        ElementTable table = table();
        BlockPos left = new BlockPos(0, 64, 0);
        BlockPos receiver = new BlockPos(1, 64, 0);
        BlockPos right = new BlockPos(2, 64, 0);
        Map<BlockPos, FluidContent> state = Map.of(
                left, volumeContent(table, 1.0),
                right, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos -> {
            if (pos.getY() != 64 || pos.getZ() != 0) {
                return 0.0;
            }
            if (pos.equals(receiver)) {
                return 0.5;
            }
            return pos.equals(left) || pos.equals(right) ? 1.0 : 0.0;
        };
        for (int tick = 0; tick < 600; tick++) {
            state = LiquidFlowSystem.step(table, state, geometry);
        }
        double leftVolume = VolumeModel.volume(table, state.getOrDefault(left, FluidContent.EMPTY));
        double receiverVolume = VolumeModel.volume(table, state.getOrDefault(receiver, FluidContent.EMPTY));
        double rightVolume = VolumeModel.volume(table, state.getOrDefault(right, FluidContent.EMPTY));
        assertEquals(2.0, leftVolume + receiverVolume + rightVolume, 1.0e-5);
        assertTrue(receiverVolume <= 0.5 + 1.0e-9);
        assertEquals(0.4, receiverVolume, 1.0e-4);
        assertEquals(0.8, leftVolume, 1.0e-4);
        assertEquals(0.8, rightVolume, 1.0e-4);
    }

    @Test
    void gravityMovesFullCellDownBeforeLateralSpread() {
        ElementTable table = table();
        BlockPos source = new BlockPos(0, 64, 0);
        BlockPos below = new BlockPos(0, 63, 0);
        BlockPos side = new BlockPos(1, 64, 0);
        Map<BlockPos, FluidContent> initial = Map.of(source, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos -> 1.0;
        Map<BlockPos, FluidContent> result = LiquidFlowSystem.step(table, initial, geometry);
        assertEquals(1.0, VolumeModel.volume(table, result.getOrDefault(below, FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table, result.getOrDefault(side, FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table, result.getOrDefault(source, FluidContent.EMPTY)), 1.0e-9);
    }

    @Test
    void singleSourceStopsAtCoarsePuddleInsteadOfThinFilm() {
        ElementTable table = table();
        BlockPos source = new BlockPos(0, 64, 0);
        Map<BlockPos, FluidContent> initial = Map.of(source, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos -> pos.getY() == 64 ? 1.0 : 0.0;
        Map<BlockPos, FluidContent> settled = initial;
        for (int step = 0; step < 200; step++) {
            settled = LiquidFlowSystem.step(table, settled, geometry);
        }
        assertEquals(9, settled.size());
        double layer = 1.0 / 9.0;
        assertEquals(layer, VolumeModel.volume(table, settled.get(source)), 1.0e-4);
        assertEquals(0.0, VolumeModel.volume(table,
                settled.getOrDefault(new BlockPos(2, 64, 0), FluidContent.EMPTY)), 1.0e-9);
        assertEquals(settled, LiquidFlowSystem.step(table, settled, geometry));
    }

    @Test
    void singleSourceWetsCardinalsBeforeDiagonals() {
        ElementTable table = table();
        BlockPos source = new BlockPos(0, 64, 0);
        Map<BlockPos, FluidContent> initial = Map.of(source, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos -> pos.getY() == 64 ? 1.0 : 0.0;
        Map<BlockPos, FluidContent> first = LiquidFlowSystem.step(table, initial, geometry);
        assertEquals(0.5, VolumeModel.volume(table, first.get(source)), 1.0e-9);
        assertEquals(0.125, VolumeModel.volume(table,
                first.get(source.east())), 1.0e-9);
        assertEquals(0.125, VolumeModel.volume(table,
                first.get(source.north())), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table,
                first.getOrDefault(source.offset(1, 0, 1), FluidContent.EMPTY)), 1.0e-9);
    }

    @Test
    void coarsePuddleExtendsTowardAdjacentDrop() {
        ElementTable table = table();
        BlockPos source = new BlockPos(0, 64, 0);
        BlockPos drop = new BlockPos(-2, 64, 0);
        Map<BlockPos, FluidContent> initial = Map.of(source, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos -> {
            if (pos.equals(drop.below())) {
                return 1.0;
            }
            return pos.getY() == 64 ? 1.0 : 0.0;
        };
        Map<BlockPos, FluidContent> settled = initial;
        for (int step = 0; step < 200; step++) {
            settled = LiquidFlowSystem.step(table, settled, geometry);
        }
        double drained = VolumeModel.volume(table, settled.getOrDefault(drop.below(),
                FluidContent.EMPTY));
        assertTrue(drained > 0.01);
        double total = 0.0;
        for (FluidContent content : settled.values()) {
            total += VolumeModel.volume(table, content);
        }
        assertEquals(1.0, total, 1.0e-5);
    }

    @Test
    void unsupportedWaterFallsCardinallyWithoutDiagonalUmbrella() {
        ElementTable table = table();
        BlockPos source = new BlockPos(0, 64, 0);
        BlockPos pillar = new BlockPos(0, 63, 0);
        Map<BlockPos, FluidContent> initial = Map.of(source, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos -> {
            if (pos.equals(pillar)) {
                return 0.0;
            }
            return pos.getY() == 64 || pos.getY() == 63 ? 1.0 : 0.0;
        };
        Map<BlockPos, FluidContent> result = LiquidFlowSystem.step(table, initial, geometry);
        assertEquals(0.5, VolumeModel.volume(table, result.get(source)), 1.0e-9);
        assertEquals(0.125, VolumeModel.volume(table, result.get(source.east())), 1.0e-9);
        assertEquals(0.125, VolumeModel.volume(table, result.get(source.north())), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table,
                result.getOrDefault(source.offset(1, 0, 1), FluidContent.EMPTY)), 1.0e-9);
        Map<BlockPos, FluidContent> next = LiquidFlowSystem.step(table, result, geometry);
        assertEquals(0.0, VolumeModel.volume(table,
                next.getOrDefault(source.offset(1, 0, 1), FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table,
                next.getOrDefault(source.offset(1, -1, 1), FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.125, VolumeModel.volume(table, next.get(source.east().below())), 1.0e-9);
    }

    @Test
    void containedWaterloggedCellFillsEqualizesByHeadAndFlowsOut() {
        ElementTable table = table();
        BlockPos source = new BlockPos(0, 64, 0);
        BlockPos stairs = new BlockPos(1, 64, 0);
        LiquidFlowSystem.Geometry geometry = new LiquidFlowSystem.Geometry() {
            @Override
            public double capacity(BlockPos pos) {
                if (pos.equals(source)) {
                    return 1.0;
                }
                return pos.equals(stairs) ? 0.25 : 0.0;
            }

            @Override
            public boolean contained(BlockPos pos) {
                return pos.equals(stairs);
            }
        };
        Map<BlockPos, FluidContent> initial = Map.of(source, volumeContent(table, 1.0));
        Map<BlockPos, FluidContent> filled = LiquidFlowSystem.step(table, initial, geometry);
        assertEquals(0.75, VolumeModel.volume(table, filled.get(source)), 1.0e-9);
        assertEquals(0.25, VolumeModel.volume(table, filled.get(stairs)), 1.0e-9);
        Map<BlockPos, FluidContent> settled = filled;
        for (int step = 0; step < 80; step++) {
            settled = LiquidFlowSystem.step(table, settled, geometry);
        }
        assertEquals(0.8, VolumeModel.volume(table, settled.get(source)), 1.0e-9);
        assertEquals(0.2, VolumeModel.volume(table, settled.get(stairs)), 1.0e-9);
        LiquidFlowSystem.Geometry openNeighbour = new LiquidFlowSystem.Geometry() {
            @Override
            public double capacity(BlockPos pos) {
                if (pos.equals(stairs)) {
                    return 0.25;
                }
                return pos.equals(new BlockPos(2, 64, 0)) ? 1.0 : 0.0;
            }

            @Override
            public boolean contained(BlockPos pos) {
                return pos.equals(stairs);
            }
        };
        Map<BlockPos, FluidContent> fullStairs = Map.of(stairs, volumeContent(table, 0.25));
        Map<BlockPos, FluidContent> after = fullStairs;
        for (int step = 0; step < 80; step++) {
            after = LiquidFlowSystem.step(table, after, openNeighbour);
        }
        assertEquals(0.05, VolumeModel.volume(table, after.get(stairs)), 1.0e-9);
        assertEquals(0.2, VolumeModel.volume(table, after.get(stairs.east())), 1.0e-9);
    }

    @Test
    void partialContainedCellAtHigherHeadFlowsOutToLowerFreeFilm() {
        ElementTable table = table();
        BlockPos film = new BlockPos(0, 64, 0);
        BlockPos stairs = new BlockPos(1, 64, 0);
        LiquidFlowSystem.Geometry geometry = new LiquidFlowSystem.Geometry() {
            @Override
            public double capacity(BlockPos pos) {
                if (pos.equals(film)) {
                    return 1.0;
                }
                return pos.equals(stairs) ? 0.25 : 0.0;
            }

            @Override
            public boolean contained(BlockPos pos) {
                return pos.equals(stairs);
            }
        };
        Map<BlockPos, FluidContent> initial = Map.of(
                film, volumeContent(table, 0.2),
                stairs, volumeContent(table, 0.15));
        Map<BlockPos, FluidContent> result = initial;
        for (int step = 0; step < 80; step++) {
            result = LiquidFlowSystem.step(table, result, geometry);
        }
        assertEquals(0.28, VolumeModel.volume(table, result.get(film)), 1.0e-9);
        assertEquals(0.07, VolumeModel.volume(table, result.get(stairs)), 1.0e-9);
    }

    @Test
    void sealedCellNeitherDrainsNorReceivesSideFlow() {
        ElementTable table = table();
        BlockPos free = new BlockPos(0, 64, 0);
        BlockPos cauldron = new BlockPos(1, 64, 0);
        LiquidFlowSystem.Geometry geometry = new LiquidFlowSystem.Geometry() {
            @Override
            public double capacity(BlockPos pos) {
                return pos.equals(free) || pos.equals(cauldron) ? 1.0 : 0.0;
            }

            @Override
            public boolean sealed(BlockPos pos) {
                return pos.equals(cauldron);
            }
        };
        Map<BlockPos, FluidContent> initial = Map.of(free, volumeContent(table, 1.0));
        Map<BlockPos, FluidContent> result = LiquidFlowSystem.step(table, initial, geometry);
        assertEquals(1.0, VolumeModel.volume(table, result.get(free)), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table,
                result.getOrDefault(cauldron, FluidContent.EMPTY)), 1.0e-9);
        Map<BlockPos, FluidContent> sealedFull = Map.of(cauldron, volumeContent(table, 1.0));
        Map<BlockPos, FluidContent> held = LiquidFlowSystem.step(table, sealedFull, geometry);
        assertEquals(1.0, VolumeModel.volume(table, held.get(cauldron)), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table,
                held.getOrDefault(free, FluidContent.EMPTY)), 1.0e-9);
    }

    @Test
    void shapeAmountCeilsAboveContinuousRenderSurface() {
        assertEquals(8, LiquidVolume.shapeAmount(1.0));
        assertEquals(0, LiquidVolume.shapeAmount(0.0));
        assertEquals(1, LiquidVolume.shapeAmount(0.01));
        assertEquals(2, LiquidVolume.shapeAmount(0.18));
        assertEquals(8.0 / 9.0, LiquidVolume.renderSurfaceHeight(1.0), 1.0e-9);
        assertEquals(0.18 * 8.0 / 9.0, LiquidVolume.renderSurfaceHeight(0.18), 1.0e-9);
        assertEquals(0.01 * 8.0 / 9.0, LiquidVolume.renderSurfaceHeight(0.01), 1.0e-9);
        assertEquals(0.0, LiquidVolume.renderSurfaceHeight(0.0), 0.0);
        for (int step = 1; step <= 100; step++) {
            double volume = step / 100.0;
            double shape = LiquidVolume.shapeAmount(volume) / 9.0;
            double render = LiquidVolume.renderSurfaceHeight(volume);
            assertTrue(render <= shape + 1.0e-9,
                    "render surface must stay within projected fluid shape: volume=" + volume);
        }
    }

    @Test
    void asymmetricSlopeSettlesHalfwayTowardNeighbourHeadsPerStep() {
        ElementTable table = table();
        BlockPos p0 = new BlockPos(0, 64, 0);
        BlockPos p1 = new BlockPos(1, 64, 0);
        BlockPos p2 = new BlockPos(2, 64, 0);
        BlockPos p3 = new BlockPos(3, 64, 0);
        Map<BlockPos, FluidContent> initial = Map.of(
                p0, volumeContent(table, 1.0),
                p1, volumeContent(table, 0.7),
                p2, volumeContent(table, 0.3));
        LiquidFlowSystem.Geometry geometry = pos -> pos.getY() == 64
                && pos.getZ() == 0 && pos.getX() >= 0 && pos.getX() <= 3 ? 1.0 : 0.0;
        Map<BlockPos, FluidContent> result = LiquidFlowSystem.step(table, initial, geometry);
        assertEquals(0.85, VolumeModel.volume(table, result.getOrDefault(p0, FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.65, VolumeModel.volume(table, result.getOrDefault(p1, FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.35, VolumeModel.volume(table, result.getOrDefault(p2, FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.15, VolumeModel.volume(table, result.getOrDefault(p3, FluidContent.EMPTY)), 1.0e-9);
    }

    @Test
    void projectionMapsFullCellsToSourceAndPartialCellsToFlowingLevels() {
        ElementTable table = table();
        CompositionData species = new CompositionData("W", List.of(new ElementCount(0, 1)));
        LiquidProjection.View empty = LiquidProjection.of(table, FluidContent.EMPTY, 1.0);
        assertEquals(8, empty.vanillaLevel());
        LiquidProjection.View full = LiquidProjection.of(table, volumeContent(table, 1.0), 1.0);
        assertEquals(0, full.vanillaLevel());
        assertEquals(true, full.source());
        LiquidProjection.View half = LiquidProjection.of(table, volumeContent(table, 0.5), 1.0);
        assertEquals(4, half.vanillaLevel());
        assertEquals(false, half.source());
        FluidContent baseline = WorldgenWaterBaseline.sourceCell(table, species, 300.0, 1.0);
        assertEquals(1.0, VolumeModel.volume(table, baseline), 1.0e-9);
    }

    @Test
    void stackedColumnFallsWithoutSplashingSideways() {
        ElementTable table = table();
        BlockPos top = new BlockPos(0, 65, 0);
        BlockPos bottom = top.below();
        BlockPos drop = bottom.below();
        LiquidFlowSystem.Geometry geometry = pos -> {
            if (pos.getY() >= 63 && pos.getY() <= 65 && pos.getX() == 0 && pos.getZ() == 0) {
                return 1.0;
            }
            return pos.getY() < 65 ? 1.0 : 0.0;
        };
        Map<BlockPos, FluidContent> state = Map.of(
                top, volumeContent(table, 1.0),
                bottom, volumeContent(table, 1.0));
        state = LiquidFlowSystem.step(table, state, geometry);
        assertEquals(0.0, VolumeModel.volume(table,
                state.getOrDefault(top.east(), FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table,
                state.getOrDefault(top.north(), FluidContent.EMPTY)), 1.0e-9);
        assertEquals(1.0, VolumeModel.volume(table, state.get(top)), 1.0e-9);
        assertEquals(0.0625, VolumeModel.volume(table, state.get(bottom)), 1.0e-9);
        assertEquals(0.9375, VolumeModel.volume(table, state.get(drop)), 1.0e-9);
    }

    @Test
    void thinCellUnderUpperLiquidStillDrainsDownward() {
        ElementTable table = table();
        BlockPos top = new BlockPos(0, 65, 0);
        BlockPos source = top.below();
        BlockPos below = source.below();
        LiquidFlowSystem.Geometry geometry = pos -> pos.getX() == 0 && pos.getZ() == 0
                && pos.getY() >= 63 && pos.getY() <= 65 ? 1.0 : 0.0;
        Map<BlockPos, FluidContent> initial = Map.of(
                top, volumeContent(table, 0.01),
                source, volumeContent(table, 0.05));
        Map<BlockPos, FluidContent> result = LiquidFlowSystem.step(table, initial, geometry);
        assertEquals(0.025, VolumeModel.volume(table,
                result.getOrDefault(below, FluidContent.EMPTY)), 1.0e-9);
        double total = result.values().stream()
                .mapToDouble(content -> VolumeModel.volume(table, content)).sum();
        assertEquals(0.06, total, 1.0e-9);
    }

    @Test
    void viscousFluidTransfersSlowerThanInviscid() {
        ElementTable table = table();
        BlockPos left = new BlockPos(0, 64, 0);
        BlockPos right = new BlockPos(1, 64, 0);
        Map<BlockPos, FluidContent> initial = Map.of(left, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry normal = pos -> pos.equals(left) || pos.equals(right) ? 1.0 : 0.0;
        LiquidFlowSystem.Geometry viscous = new LiquidFlowSystem.Geometry() {
            @Override
            public double capacity(BlockPos pos) {
                return pos.equals(left) || pos.equals(right) ? 1.0 : 0.0;
            }

            @Override
            public double flowScale(BlockPos pos, FluidContent content, ElementTable contentTable) {
                return 0.25;
            }
        };
        Map<BlockPos, FluidContent> fast = LiquidFlowSystem.step(table, initial, normal);
        Map<BlockPos, FluidContent> slow = LiquidFlowSystem.step(table, initial, viscous);
        double fastRight = VolumeModel.volume(table, fast.getOrDefault(right, FluidContent.EMPTY));
        double slowRight = VolumeModel.volume(table, slow.getOrDefault(right, FluidContent.EMPTY));
        assertTrue(slowRight < fastRight);
        assertEquals(0.25, slowRight / fastRight, 1.0e-9);
        assertEquals(1.0, VolumeModel.volume(table, fast.get(left))
                + fastRight, 1.0e-9);
        assertEquals(1.0, VolumeModel.volume(table, slow.get(left))
                + slowRight, 1.0e-9);
    }

    @Test
    void diagonalSpreadRequiresOpenCardinalFaces() {
        ElementTable table = table();
        BlockPos source = new BlockPos(0, 64, 0);
        BlockPos diagonal = new BlockPos(1, 64, 1);
        BlockPos east = new BlockPos(1, 64, 0);
        BlockPos south = new BlockPos(0, 64, 1);
        Map<BlockPos, FluidContent> initial = Map.of(source, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry blocked = new LiquidFlowSystem.Geometry() {
            @Override
            public double capacity(BlockPos pos) {
                return pos.equals(source) || pos.equals(diagonal)
                        || pos.equals(east) || pos.equals(south) ? 1.0 : 0.0;
            }

            @Override
            public double openFraction(BlockPos from, BlockPos to) {
                if (from.equals(source) && (to.equals(east) || to.equals(south))) {
                    return 0.0;
                }
                return 1.0;
            }
        };
        Map<BlockPos, FluidContent> result = LiquidFlowSystem.step(table, initial, blocked);
        assertEquals(1.0, VolumeModel.volume(table, result.get(source)), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table,
                result.getOrDefault(diagonal, FluidContent.EMPTY)), 1.0e-9);
    }
}
