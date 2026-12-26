package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.FunctionalMaterialSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class FunctionalMaterialCompileTest {
    @Test
    void declarationRejectsUnsupportedAxesAndInconsistentBounds() {
        var valid=JsonParser.parseString("{\"id\":\"elesora:carrier\",\"members\":[\"minecraft:stick\"],\"targets\":{\"cohesion\":0.7},\"min\":{\"cohesion\":0.4},\"elements_max\":3}");
        assertTrue(FunctionalMaterialSpec.decode(valid).result().isPresent());
        var invalid=valid.deepCopy();invalid.getAsJsonObject().getAsJsonObject("min").addProperty("cohesion",0.9);
        assertTrue(FunctionalMaterialSpec.decode(invalid).result().isEmpty());
        invalid=valid.deepCopy();invalid.getAsJsonObject().getAsJsonObject("targets").addProperty("invented_axis",0.5);
        assertTrue(FunctionalMaterialSpec.decode(invalid).result().isEmpty());
    }

    @Test
    void candidateBoundsUseWorldRelativeAxesAndDoNotTreatMissingAxesAsZero() {
        var a=new Element(0,1,1,"A","a",1,1,1,1,1,List.of(),false);
        var b=new Element(1,1,2,"B","b",3,5,5,5,5,List.of(),false);
        var table=new ElementTable(1,List.of(a,b));
        var rule=new FunctionalMaterialSpec(ResourceLocation.parse("elesora:carrier"),List.of("minecraft:stick"),
                Map.of("cohesion",0.7),Map.of("cohesion",0.4),Map.of("cohesion",0.9),2);
        assertTrue(FunctionalMaterialCompile.accepts(table,rule,List.of(new ElementCount(0,1),new ElementCount(1,1))));
        assertFalse(FunctionalMaterialCompile.accepts(table,rule,List.of(new ElementCount(0,1))));
        assertFalse(FunctionalMaterialCompile.accepts(table,rule,List.of(new ElementCount(1,1))));
    }
}
