package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ReplicaRecipeTest {
    private static ResourceLocation id(String name){return ResourceLocation.parse("test:"+name);}
    private static RecipeGraph.Slot slot(String... names){return new RecipeGraph.Slot(java.util.Arrays.stream(names).map(ReplicaRecipeTest::id).toList());}
    @Test void oneOriginalAndTwoOutputsExposeOnlyNetInputs(){
        var result=RecipeGraph.replica(id("recipe"),id("template"),2,List.of(slot("template"),slot("diamond"),slot("matrix"),slot("diamond"))).orElseThrow();
        assertEquals(List.of(id("diamond"),id("diamond"),id("matrix")),result.netInputs());
    }
    @Test void ambiguousAlternativeOrNonlinearCopiesAreNotNetEvidence(){
        assertTrue(RecipeGraph.replica(id("recipe"),id("template"),2,List.of(slot("template","other"),slot("matrix"))).isEmpty());
        assertTrue(RecipeGraph.replica(id("recipe"),id("template"),2,List.of(slot("template"),slot("template"),slot("matrix"))).isEmpty());
        assertTrue(RecipeGraph.replica(id("recipe"),id("template"),3,List.of(slot("template"),slot("matrix"))).isEmpty());
        var alternatives=RecipeGraph.replica(id("recipe"),id("template"),2,List.of(slot("template"),slot("waxed","bare"),slot("diamond"))).orElseThrow();
        assertFalse(alternatives.exactInputs());
        assertEquals(List.of(id("diamond")),alternatives.netInputs());
    }
}
