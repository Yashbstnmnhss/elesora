package com.agsl.elesora.binding.domain.food;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FoodContentTraitTest {
    private static ResourceLocation id(String path) {
        return ResourceLocation.parse("elesora:" + path);
    }

    @Test
    void cookingLossPreservesOtherElementsAndIsotopes() {
        var raw = List.of(new ElementCount(0, 1, 3), new ElementCount(1, 0, 2));
        assertEquals(List.of(new ElementCount(0, 1, 3), new ElementCount(1, 0, 1)),
                FoodSystem.removeLabile(raw, Map.of(new ElementVariantKey(1, 0), 1)).orElseThrow());
        assertTrue(FoodSystem.removeLabile(raw, Map.of(new ElementVariantKey(1, 1), 1)).isEmpty());
        assertTrue(FoodSystem.removeLabile(raw, Map.of(new ElementVariantKey(1, 0), 3)).isEmpty());
    }

    @Test
    void soupContentUsesEveryIngredientButExcludesShellAndRejectsAmbiguousCandidates() {
        var output = id("soup"); var shell = id("shell"); var a = id("a"); var b = id("b"); var c = id("c");
        var edge = new RecipeGraph.Edge(output, "minecraft:crafting", 1, List.of(
                new RecipeGraph.Slot(List.of(shell)), new RecipeGraph.Slot(List.of(a,b)), new RecipeGraph.Slot(List.of(c))), false, null);
        var first = List.of(new ElementCount(0, 2)); var second = List.of(new ElementCount(1, 1));
        var identical = Map.of(a,first,b,first,c,second);
        assertEquals(List.of(new ElementCount(0, 2), new ElementCount(1, 1)),
                FoodSystem.recipeContent(output, shell, List.of(edge), identical::get).orElseThrow());
        assertTrue(FoodSystem.recipeContent(output, shell, List.of(edge), Map.of(a,first,b,second,c,second)::get).isEmpty());
    }
}
