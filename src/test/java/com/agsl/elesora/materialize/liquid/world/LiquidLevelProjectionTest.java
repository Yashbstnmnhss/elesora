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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidLevelProjectionTest {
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
    void invalidViewProducesNoProjectedState() {
        assertNull(LiquidLevelProjection.fluidState(null));
    }

    @Test
    void savedDataTickAndClearPersistAndResetWorld() {
        ElementTable table = table();
        LiquidWorld world = new LiquidWorld();
        BlockPos left = new BlockPos(0, 64, 0);
        BlockPos right = new BlockPos(1, 64, 0);
        world.put(left, volumeContent(table, 1.0));
        FluidWorldSavedData data = new FluidWorldSavedData(world,
                FluidWorldMetadata.initial(11L), null);
        LiquidFlowSystem.Geometry geometry = pos ->
                pos.equals(left) || pos.equals(right) ? 1.0 : 0.0;
        LiquidWorldTicker.Step step = data.tick(table, geometry);
        assertTrue(step.changed());
        assertEquals(1L, data.world().lastAppliedTransaction());
        assertEquals(0.5, VolumeModel.volume(table, data.world().cell(left)), 1.0e-9);
        assertEquals(0.5, VolumeModel.volume(table, data.world().cell(right)), 1.0e-9);
        data.clear();
        assertEquals(0, data.world().size());
        assertEquals(2L, data.world().lastAppliedTransaction());
        assertEquals(Map.of(), data.world().snapshot());
    }
}
