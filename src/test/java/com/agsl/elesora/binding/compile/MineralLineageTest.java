package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MineralLineageTest {
    private static ResourceLocation id(String path) { return ResourceLocation.parse("elesora:" + path); }

    @Test
    void commonRetainedPortionRespectsVariantsAndCounts() {
        var rawA = List.of(new ElementCount(0, 1, 3), new ElementCount(1, 2));
        var rawB = List.of(new ElementCount(0, 1, 1), new ElementCount(1, 1, 2));
        var common = MineralLineage.commonCounts(List.of(rawA, rawB));
        assertEquals(List.of(new ElementCount(0, 1, 1)), common);
        var desired = List.of(new ElementCount(0, 1, 4));
        var actual = MineralLineage.retained(common, desired, counts -> true, counts -> 0.0);
        assertEquals(common, actual);
        assertTrue(MineralLineage.contains(rawA, actual));
        assertTrue(MineralLineage.contains(rawB, actual));
        assertFalse(MineralLineage.contains(rawB, desired));
        assertTrue(MineralLineage.retained(common, desired, counts -> false, counts -> 0.0).isEmpty());
    }

    @Test
    void oreGradeChangesRepresentativeMixtureWithoutLosingMineral() {
        var mineral = List.of(new ElementCount(0, 1, 2));
        var gangue = List.of(new ElementCount(1, 1));
        var components = Map.of("mineral", mineral, "gangue", gangue);
        var low = MineralLineage.oreMixture(Map.of("mineral", 0.2, "gangue", 0.8), components, "mineral");
        var high = MineralLineage.oreMixture(Map.of("mineral", 0.8, "gangue", 0.2), components, "mineral");
        assertEquals(List.of(new ElementCount(0, 1, 2), new ElementCount(1, 8)), low);
        assertEquals(List.of(new ElementCount(0, 1, 8), new ElementCount(1, 2)), high);
        assertTrue(MineralLineage.contains(low, mineral));
        assertTrue(MineralLineage.contains(high, mineral));
    }

    @Test
    void alternativeCandidatesCannotBeTreatedAsSimultaneousSources() {
        var a=id("a"); var b=id("b"); var out=id("out");
        var one=List.of(new ElementCount(0,1)); var two=List.of(new ElementCount(1,1));
        var source=Map.of(a,one,b,two);
        var alternative=new RecipeGraph.Edge(out,"minecraft:smelting",1,List.of(new RecipeGraph.Slot(List.of(a,b))),false,null);
        var combination=new RecipeGraph.Edge(out,"minecraft:crafting",1,List.of(new RecipeGraph.Slot(List.of(a)),new RecipeGraph.Slot(List.of(b))),false,null);
        assertEquals(RecipeSupportAudit.Status.UNION_ONLY, RecipeSupportAudit.inspect(alternative,one,source::get).status());
        assertEquals(RecipeSupportAudit.Status.GUARANTEED, RecipeSupportAudit.inspect(combination,List.of(one.getFirst(),two.getFirst()),source::get).status());
        assertEquals(RecipeSupportAudit.Status.UNSUPPORTED, RecipeSupportAudit.inspect(alternative,List.of(new ElementCount(0,1,1)),source::get).status());
        assertEquals(RecipeSupportAudit.Status.UNKNOWN, RecipeSupportAudit.inspect(alternative,one,Map.of(a,one)::get).status());
        assertFalse(RecipeSupportAudit.inspect(alternative,one,source::get).exactRetention());
    }
}
