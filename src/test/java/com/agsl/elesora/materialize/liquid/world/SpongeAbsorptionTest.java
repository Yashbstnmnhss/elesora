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

class SpongeAbsorptionTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false)));
    }

    private static FluidContent volumeContent(ElementTable table, double volume, double temperature) {
        CompositionData species = new CompositionData("S", List.of(new ElementCount(0, 1)));
        return FluidContent.of(species, volume / VolumeModel.molarVolume(table, species), temperature);
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void aqueousSpongeAbsorbsUpToCapacityAndLeavesRemainder() {
        ElementTable table = table();
        FluidContainer sponge = new FluidContainer(0.5, FluidContent.EMPTY);
        SpongeAbsorption.Plan plan = SpongeAbsorption.absorb(table,
                volumeContent(table, 0.8, 300.0), sponge, true);
        assertEquals(0.5, VolumeModel.volume(table, plan.absorbed()), 1.0e-9);
        assertEquals(0.3, VolumeModel.volume(table, plan.sourceRemaining()), 1.0e-9);
        assertEquals(0.5, plan.held().volume(table), 1.0e-9);
        SpongeAbsorption.Plan dry = SpongeAbsorption.absorb(table,
                volumeContent(table, 0.8, 300.0), sponge, false);
        assertTrue(dry.absorbed().empty());
        assertEquals(0.8, VolumeModel.volume(table, dry.sourceRemaining()), 1.0e-9);
    }
}
