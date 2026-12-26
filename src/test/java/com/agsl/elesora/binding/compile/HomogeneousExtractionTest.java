package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class HomogeneousExtractionTest {
    @Test
    void commonExtractionIncludesEveryRealSourceNotJustPreferredRecipe() {
        var a = ResourceLocation.parse("elesora:source_a");
        var b = ResourceLocation.parse("elesora:source_b");
        var out = ResourceLocation.parse("elesora:rod");
        var first = new RecipeGraph.Slot(List.of(a));
        var second = new RecipeGraph.Slot(List.of(b));
        var edges = List.of(new RecipeGraph.Edge(out, "minecraft:crafting", 4, List.of(first, first), false, null),
                new RecipeGraph.Edge(out, "minecraft:crafting", 1, List.of(second, second), false, null));
        var matrix = List.of(new ElementCount(0, 1, 1));
        var sources = Map.of(a, List.of(new ElementCount(0, 1, 2), new ElementCount(1, 1)),
                b, List.of(new ElementCount(0, 1, 1), new ElementCount(1, 2, 1)));
        assertEquals(matrix, HomogeneousExtraction.common(edges, sources::get));
        assertTrue(HomogeneousExtraction.common(edges, id -> id.equals(b) ? List.of() : sources.get(id)).isEmpty());
    }
}
