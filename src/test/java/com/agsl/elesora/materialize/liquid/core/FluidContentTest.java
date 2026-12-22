package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidContentTest {
    private static CompositionData species(int element, int count) {
        return new CompositionData("X" + element, List.of(new ElementCount(element, count)));
    }

    @Test
    void constructorCanonicalizesOrderAndRejectsNegativeAmounts() {
        CompositionData first = species(0, 2);
        CompositionData second = species(1, 1);
        Map<CompositionData, Double> input = new LinkedHashMap<>();
        input.put(second, 2.0);
        input.put(first, 1.0);
        FluidContent content = new FluidContent(input, 320.0);
        assertEquals(List.of(first, second), List.copyOf(content.amounts().keySet()));
        assertEquals(3.0, content.totalMoles(), 1.0e-9);
        assertEquals(1.0 / 3.0, content.fraction(first), 1.0e-9);
        assertEquals(320.0, content.temperature(), 1.0e-9);
        assertThrows(IllegalArgumentException.class, () -> new FluidContent(Map.of(first, -1.0)));
        assertThrows(IllegalArgumentException.class, () -> new FluidContent(Map.of(CompositionData.EMPTY, 1.0)));
        assertThrows(IllegalArgumentException.class, () -> new FluidContent(Map.of(first, 1.0), Double.NaN));
    }

    @Test
    void combineAndCodecPreserveSpeciesAndAtomMoles() {
        CompositionData first = species(0, 2);
        CompositionData second = species(1, 3);
        FluidContent combined = FluidContent.combine(
                FluidContent.of(first, 1.5, 310.0), FluidContent.of(second, 0.5, 310.0));
        assertEquals(2.0, combined.totalMoles(), 1.0e-9);
        assertEquals(4.5, combined.atomMoles().values().stream().mapToDouble(Double::doubleValue).sum(), 1.0e-9);
        JsonElement json = FluidContent.CODEC.encodeStart(JsonOps.INSTANCE, combined).result().orElseThrow();
        FluidContent parsed = FluidContent.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals(combined, parsed);
        assertFalse(combined.empty());
        assertTrue(FluidContent.EMPTY.empty());
    }

    @Test
    void entriesRoundTripAndZeroAmountsAreOmitted() {
        CompositionData first = species(0, 1);
        FluidContent content = new FluidContent(Map.of(first, 0.0), 300.0);
        assertTrue(content.empty());
        FluidContent fromEntries = FluidContent.fromEntries(
                List.of(new FluidContent.Entry(first, 1.0), new FluidContent.Entry(first, 2.0)), 300.0);
        assertEquals(3.0, fromEntries.totalMoles(), 1.0e-9);
    }
}
