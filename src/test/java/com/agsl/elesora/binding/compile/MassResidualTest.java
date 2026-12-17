package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.RecipeGraph;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MassResidualTest {
    @Test
    void onlyUniqueBaseAndResolvedAuxiliaryCanExplainLoss() {
        var base = ResourceLocation.parse("elesora:test_base");
        var extra = ResourceLocation.parse("elesora:test_extra");
        var output = ResourceLocation.parse("elesora:test_product");
        var a = new RecipeGraph.Slot(List.of(base));
        var b = new RecipeGraph.Slot(List.of(extra));
        var edge = new RecipeGraph.Edge(output, "crafting", 1, List.of(a, b), false, null);
        var edges = List.of(edge);
        var proof = MassAudit.unallocated(base, 3, edges, id -> id.equals(base) ? 3 : 2).orElseThrow();
        assertEquals(2, proof.extraMass());
        assertTrue(MassAudit.unallocated(base, 7, edges, id -> 3).isEmpty());
        assertTrue(MassAudit.unallocated(base, 3, List.of(edge, edge), id -> 3).isEmpty());
        assertTrue(MassAudit.unallocated(base, 3, edges, id -> id.equals(base) ? 3 : Double.NaN).isEmpty());
        var duplicate = new RecipeGraph.Edge(output, "crafting", 1, List.of(a, a), false, null);
        assertTrue(MassAudit.unallocated(base, 3, List.of(duplicate), id -> 3).isEmpty());
    }
}
