package com.agsl.elesora.binding.domain;

import com.agsl.elesora.binding.RecipeGraph;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FinishBaseTest {
    private static final ResourceLocation PRODUCT = ResourceLocation.parse("elesora:product");
    private static final ResourceLocation BULK = ResourceLocation.parse("elesora:bulk");
    private static final ResourceLocation BASE = ResourceLocation.parse("elesora:base");
    private static final ResourceLocation FILM = ResourceLocation.parse("elesora:film");

    private static RecipeGraph.Edge edge(int count, ResourceLocation... bases) {
        return new RecipeGraph.Edge(PRODUCT, "minecraft:crafting", count, List.of(
                new RecipeGraph.Slot(List.of(FILM)), new RecipeGraph.Slot(List.of(bases))), false, null);
    }

    @Test
    void inferOnlyUnambiguousSingleAuxiliary() {
        var edge = edge(1, BASE);
        assertEquals(List.of(FILM), Domains.inferFinish(PRODUCT, BASE, List.of(edge)));
        assertTrue(Domains.inferFinish(PRODUCT, BASE, List.of(edge, edge)).isEmpty());
        assertTrue(Domains.inferFinish(PRODUCT, BASE, List.of(edge(2, BASE))).isEmpty());
        assertTrue(Domains.inferFinish(PRODUCT, BASE, List.of(edge(1, BASE, BULK))).isEmpty());
        assertTrue(Domains.inferFinish(PRODUCT, BULK, List.of(edge)).isEmpty());
    }

    @Test
    void requireUniqueSingleYieldSubstrate() {
        var parts = List.of(FILM);
        var witnessed = new RecipeGraph.Edge(PRODUCT, "minecraft:crafting", 1, edge(1, BASE).slots(), false, BASE.toString());
        assertEquals(BASE, Domains.finishBase(PRODUCT, BULK, parts, List.of(witnessed)));
        var conflicting = new RecipeGraph.Edge(PRODUCT, "minecraft:crafting", 1, edge(1, BASE).slots(), false, FILM.toString());
        assertNull(Domains.finishBase(PRODUCT, BULK, parts, List.of(conflicting)));
        assertEquals(BASE, Domains.finishBase(PRODUCT, BULK, parts, List.of(edge(4, BULK), edge(1, BASE))));
        assertNull(Domains.finishBase(PRODUCT, BULK, parts, List.of(edge(1, BASE), edge(1, BULK))));
        assertNull(Domains.finishBase(PRODUCT, BULK, parts, List.of(edge(1, BASE, BULK))));
        assertNull(Domains.finishBase(PRODUCT, BULK, parts, List.of(edge(1, FILM))));
        assertEquals(BULK, Domains.finishBase(PRODUCT, BULK, parts, List.of()));
    }
}
