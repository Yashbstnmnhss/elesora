package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class MaterialEvidenceClosureTest {
    private static ResourceLocation id(String value) { return ResourceLocation.parse("elesora:"+value); }
    private static RecipeGraph.Edge edge(ResourceLocation out,RecipeGraph.Slot... slots) {
        return new RecipeGraph.Edge(out,"minecraft:crafting",1,List.of(slots),false,null);
    }
    @Test
    void actualAssemblyPartPropagatesDeclaredModelRatherThanCertifyingIt() {
        var a=id("declared");var b=id("container");var c=id("nested");
        var values=new java.util.TreeMap<ResourceLocation,MaterialEvidenceAudit.Evidence>();
        values.put(a,new MaterialEvidenceAudit.Evidence(a,MaterialEvidenceAudit.Support.DECLARED_FUNCTIONAL_MODEL,List.of(),List.of()));
        values.put(b,new MaterialEvidenceAudit.Evidence(b,MaterialEvidenceAudit.Support.CONTAINER_MODEL,List.of(),List.of()));
        values.put(c,new MaterialEvidenceAudit.Evidence(c,MaterialEvidenceAudit.Support.RECIPE_REFERENCE,List.of(),List.of()));
        MaterialEvidenceAudit.propagatePartDependencies(values,Map.of(b,Set.of(a),c,Set.of(b)));
        assertEquals(MaterialEvidenceAudit.Support.ASSEMBLY_FUNCTIONAL_MODEL,values.get(b).support());
        assertEquals(MaterialEvidenceAudit.Support.ASSEMBLY_FUNCTIONAL_MODEL,values.get(c).support());
    }

    @Test
    void unknownSourcePropagatesAcrossChainsAndCircularRecipesCannotCertifyThemselves() {
        var anchor=id("known");var unknown=id("unknown");var first=id("first");var next=id("next");
        var cycleA=id("cycle_a");var cycleB=id("cycle_b");var choice=id("choice");
        var graph=Map.of(first,List.of(edge(first,new RecipeGraph.Slot(List.of(unknown)))),
                next,List.of(edge(next,new RecipeGraph.Slot(List.of(first)),new RecipeGraph.Slot(List.of(anchor)))),
                cycleA,List.of(edge(cycleA,new RecipeGraph.Slot(List.of(cycleB)))),
                cycleB,List.of(edge(cycleB,new RecipeGraph.Slot(List.of(cycleA)))),
                choice,List.of(edge(choice,new RecipeGraph.Slot(List.of(unknown,anchor)))));
        var proven=MaterialEvidenceAudit.provenRecipeClosure(graph,Set.of(anchor),graph.keySet());
        assertEquals(Set.of(anchor,choice),proven);
    }
}
