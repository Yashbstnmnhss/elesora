package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LiquidCalibrationTest {
    private static final ResourceLocation WATER = ResourceLocation.parse("minecraft:water_bucket");
    private static final ResourceLocation LAVA = ResourceLocation.parse("minecraft:lava_bucket");

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 2.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 5, 8.0, 6, 9.0, List.of(), false)));
    }

    @AfterEach
    void reset() {
        CompositionStore.clear();
        LiquidCalibration.reset();
    }

    @Test
    void anchorsBecomeExactFixedPoints() {
        CompositionStore.put(WATER, List.of(new ElementCount(0, 1)));
        CompositionStore.put(LAVA, List.of(new ElementCount(1, 1)));
        LiquidCalibration.calibrate(table());
        FluidRules rules = FluidRules.get();

        LiquidProperties water = LiquidProperties.of(table(), CompositionStore.get(WATER));
        LiquidProperties lava = LiquidProperties.of(table(), CompositionStore.get(LAVA),
                1300.0);

        assertEquals(rules.anchor("neutral").density(), water.density());
        assertEquals(rules.anchor("neutral").viscosity(), water.viscosity());
        assertEquals(rules.anchor("hot").density(), lava.density());
        assertEquals(rules.anchor("hot").viscosity(), lava.viscosity());
        assertEquals(rules.anchor("neutral").light(), water.light());
        assertEquals(rules.anchor("hot").light(), lava.light());
        assertFalse(water.hot());
        assertTrue(lava.hot());
    }

    @Test
    void valuesBetweenAnchorsInterpolateAndOutsideAreClamped() {
        CompositionStore.put(WATER, List.of(new ElementCount(0, 1)));
        CompositionStore.put(LAVA, List.of(new ElementCount(1, 1)));
        LiquidCalibration.calibrate(table());
        LiquidCalibration.Mapping mapping = LiquidCalibration.get();

        int mid = mapping.density((mapping.cohesionLow() + mapping.cohesionHigh()) / 2.0);
        assertTrue(mid > mapping.densityLow() && mid < mapping.densityHigh());

        assertEquals(mapping.densityHigh(), mapping.density(mapping.cohesionHigh() + 50.0));
        assertEquals(mapping.densityLow(), mapping.density(mapping.cohesionLow() - 50.0));
    }

    @Test
    void missingAnchorCompositionFallsBackToRules() {
        LiquidCalibration.calibrate(table());
        LiquidCalibration.Mapping mapping = LiquidCalibration.get();
        FluidRules rules = FluidRules.DEFAULT;
        assertEquals(rules.densityBase(), mapping.density(0.0));
        assertEquals(rules.viscosityBase(), mapping.viscosity(0.0));
        assertEquals(0, mapping.light(0.0));
    }
}
