package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.ContainerSpec;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PressureModelTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false)));
    }

    private static FluidContent volumeContent(ElementTable table, double volume) {
        CompositionData species = new CompositionData("P", List.of(new ElementCount(0, 1)));
        return FluidContent.of(species, volume / VolumeModel.molarVolume(table, species), 300.0);
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void pressureUsesIdealGasAndStrengthUsesWeakestWall() {
        assertEquals(0.0, PressureModel.pressure(0.0, 300.0, 1.0, 0.012), 1.0e-12);
        assertEquals(36.0, PressureModel.pressure(10.0, 300.0, 1.0, 0.012), 1.0e-9);
        assertEquals(Double.POSITIVE_INFINITY, PressureModel.pressure(1.0, 300.0, 0.0, 0.012));
        assertEquals(2.0, PressureModel.weakestStrength(List.of(5.0, 2.0, 9.0)), 1.0e-12);
        assertEquals(0.0, PressureModel.weakestStrength(List.of()));
        ContainerSpec container = new ContainerSpec("tank", 0.5, 2.0, 4.0);
        assertEquals(4.0, PressureModel.effectiveStrength(container, List.of()), 1.0e-12);
        assertEquals(2.0, PressureModel.effectiveStrength(container, List.of(2.0, 9.0)), 1.0e-12);
    }

    @Test
    void burstReleasesOnlyMovableContentAndKeepsPendingRemainder() {
        ElementTable table = table();
        FluidContent content = volumeContent(table, 1.0);
        PressureModel.BurstPlan safe = PressureModel.assess(table, content, 50.0, 10.0, 300.0,
                1.0, 0.012, 0.4);
        assertFalse(safe.burst());
        assertTrue(safe.released().empty());
        assertTrue(safe.pending().empty());
        PressureModel.BurstPlan burst = PressureModel.assess(table, content, 10.0, 10.0, 300.0,
                1.0, 0.012, 0.4);
        assertTrue(burst.burst());
        assertEquals(0.4, VolumeModel.volume(table, burst.released()), 1.0e-9);
        assertEquals(0.6, VolumeModel.volume(table, burst.pending()), 1.0e-9);
        assertEquals(10.0, burst.releasedGasMoles(), 1.0e-9);
        assertEquals(content.totalMoles(),
                burst.released().totalMoles() + burst.pending().totalMoles(), 1.0e-9);
    }
}
