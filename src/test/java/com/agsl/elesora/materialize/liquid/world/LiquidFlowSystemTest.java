package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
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
}
