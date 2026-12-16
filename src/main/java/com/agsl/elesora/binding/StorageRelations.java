package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class StorageRelations {
    private StorageRelations() {
    }

    public static Map<ResourceLocation, List<ResourceLocation>> graph(List<StorageSpec> specs) {
        Map<ResourceLocation, List<ResourceLocation>> result = new LinkedHashMap<>();
        for (StorageSpec spec : specs) {
            result.put(spec.block(), List.of(spec.ingot()));
        }
        return result;
    }

    public static boolean cyclic(List<StorageSpec> specs) {
        Map<ResourceLocation, List<ResourceLocation>> graph = graph(specs);
        Set<ResourceLocation> done = new HashSet<>();
        for (ResourceLocation start : graph.keySet()) {
            if (visit(start, graph, new HashSet<>(), done)) {
                return true;
            }
        }
        return false;
    }

    private static boolean visit(ResourceLocation node, Map<ResourceLocation, List<ResourceLocation>> graph,
                                Set<ResourceLocation> active, Set<ResourceLocation> done) {
        if (!active.add(node)) {
            return true;
        }
        if (done.contains(node)) {
            active.remove(node);
            return false;
        }
        for (ResourceLocation next : graph.getOrDefault(node, List.of())) {
            if (visit(next, graph, active, done)) {
                return true;
            }
        }
        active.remove(node);
        done.add(node);
        return false;
    }

    public static List<String> validate(List<StorageSpec> specs) {
        List<String> errors = new ArrayList<>();
        Map<ResourceLocation, StorageSpec> byBlock = new HashMap<>();
        for (StorageSpec spec : specs) {
            StorageSpec previous = byBlock.putIfAbsent(spec.block(), spec);
            if (previous != null) {
                errors.add("duplicate storage block " + spec.block());
            }
            if (spec.block().equals(spec.ingot())) {
                errors.add("storage block and ingot are the same " + spec.block());
            }
        }
        if (cyclic(specs)) {
            errors.add("storage relation forms a cycle");
        }
        return List.copyOf(errors);
    }

    public static Map<ResourceLocation, Double> factors(List<StorageSpec> specs,
                                                         Map<ResourceLocation, Double> anchors) {
        List<MassFactors.Edge> edges = new ArrayList<>();
        for (StorageSpec spec : specs) {
            edges.add(spec.edge());
        }
        return MassFactors.propagate(anchors, edges, 8);
    }
}
