package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ReplicaMaterialTest {
    private static ResourceLocation id(String n){return ResourceLocation.parse("test:"+n);}
    @Test void alternativeNetInputsRetainOnlyCommonVariantAmounts(){
        var copy=new RecipeGraph.Replica(id("recipe"),id("template"),List.of(
                new RecipeGraph.Slot(List.of(id("bare"),id("coated"))),new RecipeGraph.Slot(List.of(id("gem")))));
        var sources=Map.of(id("bare"),List.of(new ElementCount(0,0,2)),id("coated"),List.of(new ElementCount(0,0,2),new ElementCount(1,0,1)),
                id("gem"),List.of(new ElementCount(2,0,3)));
        assertEquals(List.of(new ElementCount(0,0,2),new ElementCount(2,0,3)),ReplicaCompile.netComposition(copy,sources::get));
        assertTrue(ReplicaCompile.netComposition(copy,key->key.equals(id("bare"))?null:sources.get(key)).isEmpty());
    }
}
