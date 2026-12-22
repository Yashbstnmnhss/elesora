package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidContainerTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false)));
    }

    private static CompositionData species() {
        return new CompositionData("C", List.of(new ElementCount(0, 1)));
    }

    private static FluidContent volumeContent(ElementTable table, double volume, double temperature) {
        return FluidContent.of(species(), volume / VolumeModel.molarVolume(table, species()), temperature);
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void fillAndPourConserveVolumeAndRejectOverflow() {
        ElementTable table = table();
        FluidContainer empty = new FluidContainer(1.0, FluidContent.EMPTY);
        FluidContainer.Fill fill = empty.fill(table, volumeContent(table, 1.4, 310.0));
        assertEquals(1.0, VolumeModel.volume(table, fill.accepted()), 1.0e-9);
        assertEquals(0.4, VolumeModel.volume(table, fill.remaining()), 1.0e-9);
        assertEquals(1.0, fill.container().volume(table), 1.0e-9);
        FluidContainer.Fill full = fill.container().fill(table, volumeContent(table, 0.5, 300.0));
        assertTrue(full.accepted().empty());
        assertEquals(0.5, VolumeModel.volume(table, full.remaining()), 1.0e-9);
        FluidContainer.Pour pour = fill.container().pour(table, 0.6);
        assertEquals(0.6, VolumeModel.volume(table, pour.withdrawn()), 1.0e-9);
        assertEquals(0.4, pour.container().volume(table), 1.0e-9);
        FluidContainer.Pour rest = pour.container().pour(table, 1.0);
        assertTrue(rest.container().content().empty());
        assertEquals(0.4, VolumeModel.volume(table, rest.withdrawn()), 1.0e-9);
    }
}
