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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidTransferFlowTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 8.0, 7.0, 6.0, 5.0, List.of(), false)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("F" + element, List.of(new ElementCount(element, count)));
    }

    private static FluidContent volumeContent(ElementTable table, CompositionData species,
                                               double volume, double temperature) {
        double molar = VolumeModel.molarVolume(table, species);
        return FluidContent.of(species, volume / molar, temperature);
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void splitConservesSpeciesAndDerivedVolume() {
        ElementTable table = table();
        CompositionData first = species(0, 2);
        FluidContent source = volumeContent(table, first, 1.0, 320.0);
        LiquidTransfer.Split split = LiquidTransfer.split(table, source, 0.4);
        assertEquals(0.4, VolumeModel.volume(table, split.portion()), 1.0e-9);
        assertEquals(0.6, VolumeModel.volume(table, split.remaining()), 1.0e-9);
        assertEquals(source.totalMoles(), split.portion().totalMoles() + split.remaining().totalMoles(), 1.0e-9);
        assertEquals(320.0, split.portion().temperature(), 1.0e-9);
    }

    @Test
    void creditChecksCapacityAndMixesTemperature() {
        ElementTable table = table();
        FluidContent target = volumeContent(table, species(0, 1), 0.5, 300.0);
        FluidContent moved = volumeContent(table, species(1, 1), 0.5, 400.0);
        FluidContent credited = LiquidTransfer.credit(table, target, moved, 1.0);
        assertNotNull(credited);
        assertEquals(1.0, VolumeModel.volume(table, credited), 1.0e-9);
        assertTrue(credited.temperature() > 300.0 && credited.temperature() < 400.0);
        assertNull(LiquidTransfer.credit(table, target, moved, 0.9));
        assertEquals(0.25, VolumeModel.volume(table, LiquidTransfer.split(table,
                volumeContent(table, species(0, 1), 0.5, 300.0), 0.25).portion()), 1.0e-9);
    }

    @Test
    void multiSourceFlowDoesNotOverfillTargetAndConservesMaterial() {
        ElementTable table = table();
        BlockPos left = new BlockPos(0, 64, 0);
        BlockPos right = new BlockPos(2, 64, 0);
        BlockPos target = new BlockPos(1, 63, 0);
        FluidContent first = volumeContent(table, species(0, 1), 0.7, 300.0);
        FluidContent second = volumeContent(table, species(1, 1), 0.7, 380.0);
        Map<BlockPos, FluidContent> initial = Map.of(left, first, right, second);
        Map<BlockPos, Double> capacities = Map.of(target, 1.0);
        Map<BlockPos, FluidContent> result = LiquidFlow.settle(table, initial, capacities, List.of(
                new LiquidFlow.Edge(left, target, 0.7, true),
                new LiquidFlow.Edge(right, target, 0.7, true)));
        assertTrue(VolumeModel.volume(table, result.getOrDefault(target, FluidContent.EMPTY)) <= 1.0 + 1.0e-9);
        double totalVolume = 0.0;
        for (FluidContent content : result.values()) {
            totalVolume += VolumeModel.volume(table, content);
        }
        assertEquals(1.4, totalVolume, 1.0e-9);
        assertEquals(first.totalMoles() + second.totalMoles(),
                result.getOrDefault(left, FluidContent.EMPTY).totalMoles()
                        + result.getOrDefault(right, FluidContent.EMPTY).totalMoles()
                        + result.getOrDefault(target, FluidContent.EMPTY).totalMoles(), 1.0e-9);
    }

    @Test
    void downwardEdgesAreServedBeforeLateralEdges() {
        ElementTable table = table();
        BlockPos source = new BlockPos(0, 64, 0);
        BlockPos down = new BlockPos(0, 63, 0);
        BlockPos side = new BlockPos(1, 64, 0);
        FluidContent content = volumeContent(table, species(0, 1), 1.0, 300.0);
        Map<BlockPos, FluidContent> result = LiquidFlow.settle(table,
                Map.of(source, content),
                Map.of(down, 1.0, side, 1.0),
                List.of(new LiquidFlow.Edge(source, side, 1.0, false),
                        new LiquidFlow.Edge(source, down, 1.0, true)));
        assertEquals(1.0, VolumeModel.volume(table, result.getOrDefault(down, FluidContent.EMPTY)), 1.0e-9);
        assertEquals(0.0, VolumeModel.volume(table, result.getOrDefault(side, FluidContent.EMPTY)), 1.0e-9);
    }

}
