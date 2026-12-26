package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.RecipeGraph;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BindingFormCalibrationTest {
    @Test
    void onlyRealMatchingReversibleSlotRatiosQualify() {
        var a=ResourceLocation.parse("elesora:a");var b=ResourceLocation.parse("elesora:b");
        var slot=new RecipeGraph.Slot(List.of(a));
        var pack=new RecipeGraph.Edge(b,"minecraft:crafting",1,Collections.nCopies(9,slot),false,null);
        var unpack=new RecipeGraph.Edge(a,"minecraft:crafting",9,List.of(new RecipeGraph.Slot(List.of(b))),false,null);
        assertEquals(9,BindingFormCalibration.packingRatio(b,a,List.of(pack),List.of(unpack)));
        assertEquals(0,BindingFormCalibration.packingRatio(b,a,List.of(pack),List.of()));
        var wrong=new RecipeGraph.Edge(a,"minecraft:crafting",8,List.of(new RecipeGraph.Slot(List.of(b))),false,null);
        assertEquals(0,BindingFormCalibration.packingRatio(b,a,List.of(pack),List.of(wrong)));
        var ambiguous=new RecipeGraph.Edge(b,"minecraft:crafting",1,Collections.nCopies(9,new RecipeGraph.Slot(List.of(a,b))),false,null);
        assertEquals(0,BindingFormCalibration.packingRatio(b,a,List.of(ambiguous),List.of(unpack)));
    }
}
