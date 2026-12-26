package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ThermalTransformTest {
    private static ResourceLocation id(String path) { return ResourceLocation.parse("elesora:" + path); }

    @Test
    void thermalAlternativesMustAllAgree() {
        var a = id("a"); var b = id("b"); var out = id("out");
        var recipe = new RecipeGraph.Edge(out, "minecraft:smelting", 1,
                List.of(new RecipeGraph.Slot(List.of(a, b))), false, null);
        var expected = List.of(new ElementCount(1, 2));
        assertEquals(expected, ThermalTransform.consensus(List.of(recipe), input -> Optional.of(expected)).orElseThrow());
        assertTrue(ThermalTransform.consensus(List.of(recipe), input -> input.equals(a)
                ? Optional.of(expected) : Optional.empty()).isEmpty());
        assertTrue(ThermalTransform.consensus(List.of(recipe), input -> input.equals(a)
                ? Optional.of(expected) : Optional.of(List.of(new ElementCount(2, 1)))).isEmpty());
        var craft = new RecipeGraph.Edge(out, "minecraft:crafting", 1,
                List.of(new RecipeGraph.Slot(List.of(a))), false, null);
        assertTrue(ThermalTransform.consensus(List.of(recipe, craft), input -> Optional.of(expected)).isEmpty());
    }
}
