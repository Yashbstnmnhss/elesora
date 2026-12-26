package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.RecipeGraph;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ObservedLuminousAssemblyCompileTest {
    private static ResourceLocation id(String value) { return ResourceLocation.parse("elesora:"+value); }
    @Test
    void uniqueUnknownIngredientRequiresEveryOtherExactSlotToBeIndependent() {
        var source=id("source");var shell=id("shell");var alternative=id("other");var output=id("output");
        var fixed=new RecipeGraph.Edge(output,"minecraft:crafting",1,List.of(new RecipeGraph.Slot(List.of(source)),new RecipeGraph.Slot(List.of(shell))),false,null);
        var poly=new RecipeGraph.Edge(output,"minecraft:crafting",1,List.of(new RecipeGraph.Slot(List.of(source)),new RecipeGraph.Slot(List.of(shell,alternative))),false,null);
        assertEquals(List.of(shell),ObservedLuminousAssemblyCompile.independentInputs(fixed,source,shell::equals));
        assertTrue(ObservedLuminousAssemblyCompile.independentInputs(fixed,source,id->false).isEmpty());
        assertTrue(ObservedLuminousAssemblyCompile.independentInputs(poly,source,id->true).isEmpty());
    }
}
