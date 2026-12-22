package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VolumeModelTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 8.0, 7.0, 6.0, 5.0, List.of(), false)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("S" + element, List.of(new ElementCount(element, count)));
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void volumeScalesWithAmountAndIsAdditiveForMixing() {
        ElementTable table = table();
        CompositionData first = species(0, 2);
        CompositionData second = species(1, 1);
        double oneMole = VolumeModel.molarVolume(table, first);
        assertTrue(oneMole > 0.0);
        FluidContent doubled = FluidContent.of(first, 2.0);
        assertEquals(2.0 * oneMole, VolumeModel.volume(table, doubled), 1.0e-9);
        FluidContent mix = new FluidContent(Map.of(first, 1.0, second, 2.0));
        assertEquals(VolumeModel.volume(table, FluidContent.of(first, 1.0))
                        + VolumeModel.volume(table, FluidContent.of(second, 2.0)),
                VolumeModel.volume(table, mix), 1.0e-9);
    }

    @Test
    void propertiesAreDerivedFromElementAxesAndTemperature() {
        ElementTable table = table();
        CompositionData species = species(0, 2);
        FluidProperties cold = FluidProperties.of(table, FluidContent.of(species, 1.0, 300.0));
        FluidProperties hot = FluidProperties.of(table, FluidContent.of(species, 1.0, 1300.0));
        assertTrue(hot.light() >= cold.light());
        assertTrue(hot.temperature() > cold.temperature());
        assertTrue(cold.density() > 0);
        assertEquals(300, cold.temperature());
        assertEquals(cold.tint() & 0xFFFFFF, cold.tint());
    }
}
