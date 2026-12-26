package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PigmentCompileTest {
    @Test
    void extractionRequiresExactVariantInEveryAlternative() {
        var a = ResourceLocation.parse("elesora:source_a");
        var b = ResourceLocation.parse("elesora:source_b");
        var output = ResourceLocation.parse("elesora:pigment");
        var edge = new RecipeGraph.Edge(output, "minecraft:crafting", 1,
                List.of(new RecipeGraph.Slot(List.of(a, b))), false, null);
        var matrix = List.of(new ElementCount(3, 1, 1));
        var sources = Map.of(a, List.of(new ElementCount(3, 1, 2), new ElementCount(2, 1)),
                b, List.of(new ElementCount(3, 0, 8)));
        assertFalse(PigmentCompile.supported(edge, matrix, sources::get));
        assertTrue(PigmentCompile.supported(edge, matrix,
                id -> id.equals(b) ? matrix : sources.get(id)));
        assertFalse(PigmentCompile.supported(edge, List.of(), sources::get));
    }
}
