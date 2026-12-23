package com.agsl.elesora.materialize.liquid.presentation;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.LiquidEquilibriumCache;
import com.agsl.elesora.materialize.liquid.world.LiquidFlowSystem;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidViewBuilderTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "W", "w", 1, 9.0, 0.5, 2.0, 1.0, List.of(), false),
                new Element(1, 1, 2, "S", "s", 3, 1.0, 9.0, 8.0, 9.0, List.of(), false)));
    }

    private static final CompositionData WATER = new CompositionData("W",
            List.of(new ElementCount(0, 1)));
    private static final CompositionData SALT = new CompositionData("S",
            List.of(new ElementCount(1, 1)));

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void viewIsDerivedReadOnlyOrderedAndRoundTrips() {
        ElementTable table = table();
        FluidContent water = FluidContent.of(WATER,
                1.0 / VolumeModel.molarVolume(table, WATER), 300.0);
        BlockPos first = new BlockPos(1, 64, 2);
        BlockPos second = new BlockPos(0, 64, 1);
        Map<BlockPos, FluidContent> input = new LinkedHashMap<>();
        input.put(first, water);
        input.put(second, new FluidContent(Map.of(WATER, water.amounts().get(WATER) * 0.8,
                SALT, 0.2), 300.0));
        Map<BlockPos, FluidContent> before = new LinkedHashMap<>(input);
        LiquidFlowSystem.Geometry geometry = pos -> 1.0;
        LiquidEquilibriumCache cache = new LiquidEquilibriumCache(8);
        LiquidView view = LiquidViewBuilder.build(table, input, Set.of(WATER), WATER, geometry, cache);
        assertEquals(2, view.cells().size());
        assertEquals(second.asLong(), view.cells().get(0).packedPos());
        assertEquals(first.asLong(), view.cells().get(1).packedPos());
        LiquidView.Cell full = view.cells().get(1);
        assertTrue(full.source());
        assertTrue(full.aqueous());
        assertEquals(0, full.vanillaLevel());
        assertEquals(1.0, full.fraction(), 1.0e-9);
        assertEquals(300.0, full.temperature(), 1.0e-9);
        assertTrue(full.phaseCount() >= 1);
        assertFalse(full.hot());
        assertEquals(before, input);
        LiquidView.Cell partial = view.cells().get(0);
        assertTrue(partial.fraction() < 1.0);
        assertTrue(partial.vanillaLevel() >= 1 && partial.vanillaLevel() <= 7);
        JsonElement json = LiquidView.CODEC.encodeStart(JsonOps.INSTANCE, view)
                .result().orElseThrow();
        LiquidView parsed = LiquidView.CODEC.parse(JsonOps.INSTANCE, json)
                .result().orElseThrow();
        assertEquals(view, parsed);
        Map<BlockPos, FluidContent> reversed = new LinkedHashMap<>();
        reversed.put(first, input.get(first));
        reversed.put(second, input.get(second));
        assertEquals(view, LiquidViewBuilder.build(table, reversed, Set.of(WATER), WATER,
                geometry, new LiquidEquilibriumCache(8)));
        assertEquals(LiquidView.empty(), LiquidViewBuilder.build(table, Map.of(), Set.of(WATER),
                WATER, geometry));
    }

    @Test
    void immiscibleSpeciesExposeDensityOrderedLayersOnTheViewCell() {
        ElementTable table = new ElementTable(4321L, List.of(
                new Element(0, 1, 1, "L", "l", 1, 9.0, 0.05, 2.0, 0.05, List.of(), false),
                new Element(1, 1, 1, "H", "h", 1, 9.0, 200.0, 2.0, 200.0, List.of(), false)));
        CompositionData light = new CompositionData("L", List.of(new ElementCount(0, 1)));
        CompositionData heavy = new CompositionData("H", List.of(new ElementCount(1, 1)));
        FluidContent mixed = new FluidContent(Map.of(light, 1.0, heavy, 1.0), 300.0);
        BlockPos pos = new BlockPos(2, 64, 2);
        LiquidView view = LiquidViewBuilder.build(table, Map.of(pos, mixed), Set.of(),
                null, ignored -> 10.0, new LiquidEquilibriumCache(8));
        LiquidView.Cell cell = view.cells().getFirst();
        assertEquals(2, cell.phaseCount());
        assertEquals(2, cell.layers().size());
        assertEquals(cell.volume(), cell.layers().stream().mapToDouble(LiquidView.Layer::volume)
                .sum(), 1.0e-9);
        assertTrue(cell.layers().get(0).volume() > 0.0);
        assertTrue(cell.layers().get(1).volume() > 0.0);
        LiquidFieldPayload payload = new LiquidViewPayload(view).fieldPayload();
        assertEquals(2, payload.cells().getFirst().layers().size());
    }
}
