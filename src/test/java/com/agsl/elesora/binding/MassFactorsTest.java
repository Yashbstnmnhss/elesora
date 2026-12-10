package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class MassFactorsTest {
    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    @Test
    void partitionDividesMass() {
        Map<ResourceLocation, Double> anchors = MassFactors.anchors(List.of(id("a:log")));
        List<MassFactors.Edge> edges = List.of(new MassFactors.Edge(
                id("a:planks"), 4, List.of(id("a:log")), 1.0));
        Map<ResourceLocation, Double> factors = MassFactors.propagate(anchors, edges, 4);
        assertEquals(0.25, factors.get(id("a:planks")), 0.0001);
    }

    @Test
    void mergeMultipliesMass() {
        Map<ResourceLocation, Double> anchors = MassFactors.anchors(List.of(id("a:ingot")));
        List<MassFactors.Edge> edges = List.of(new MassFactors.Edge(
                id("a:block"), 1, List.of(id("a:ingot"), id("a:ingot"), id("a:ingot"),
                        id("a:ingot"), id("a:ingot"), id("a:ingot"), id("a:ingot"),
                        id("a:ingot"), id("a:ingot")), 1.0));
        Map<ResourceLocation, Double> factors = MassFactors.propagate(anchors, edges, 4);
        assertEquals(9.0, factors.get(id("a:block")), 0.0001);
    }

    @Test
    void retentionLosesMass() {
        Map<ResourceLocation, Double> anchors = MassFactors.anchors(List.of(id("a:log")));
        List<MassFactors.Edge> edges = List.of(new MassFactors.Edge(
                id("a:charcoal"), 1, List.of(id("a:log")), 0.55));
        Map<ResourceLocation, Double> factors = MassFactors.propagate(anchors, edges, 4);
        assertEquals(0.55, factors.get(id("a:charcoal")), 0.0001);
    }

    @Test
    void cycleStaysConsistent() {
        Map<ResourceLocation, Double> anchors = MassFactors.anchors(List.of(id("a:ingot")));
        List<MassFactors.Edge> edges = List.of(
                new MassFactors.Edge(id("a:block"), 1, List.of(id("a:ingot"), id("a:ingot"),
                        id("a:ingot"), id("a:ingot"), id("a:ingot"), id("a:ingot"),
                        id("a:ingot"), id("a:ingot"), id("a:ingot")), 1.0),
                new MassFactors.Edge(id("a:ingot"), 9, List.of(id("a:block")), 1.0));
        Map<ResourceLocation, Double> factors = MassFactors.propagate(anchors, edges, 8);
        assertEquals(1.0, factors.get(id("a:ingot")), 0.01);
        assertEquals(9.0, factors.get(id("a:block")), 0.01);
    }

    @Test
    void unknownInputBlocksPropagation() {
        List<MassFactors.Edge> edges = List.of(new MassFactors.Edge(
                id("a:out"), 1, List.of(id("a:unknown")), 1.0));
        Map<ResourceLocation, Double> factors = MassFactors.propagate(Map.of(), edges, 4);
        assertTrue(!factors.containsKey(id("a:out")));
    }
}
