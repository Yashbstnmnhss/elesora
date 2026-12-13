package com.agsl.elesora.binding;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MassFactors {
    private MassFactors() {
    }

    public static Map<ResourceLocation, Double> propagate(Map<ResourceLocation, Double> anchors,
                                                          List<Edge> edges, int passes) {
        Map<ResourceLocation, Double> factors = new HashMap<>(anchors);
        for (int pass = 0; pass < passes; pass++) {
            boolean changed = false;
            for (Edge edge : edges) {
                if (edge.outputCount() <= 0 || edge.inputs().isEmpty()) {
                    continue;
                }
                double sum = 0.0;
                boolean complete = true;
                for (ResourceLocation input : edge.inputs()) {
                    Double factor = factors.get(input);
                    if (factor == null) {
                        complete = false;
                        break;
                    }
                    sum += factor;
                }
                if (!complete) {
                    continue;
                }
                double value = edge.retention() * sum / edge.outputCount();
                Double current = factors.get(edge.output());
                if (current == null || Math.abs(current - value) > 1.0e-9) {
                    factors.put(edge.output(), value);
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }
        return Map.copyOf(factors);
    }

    public static Map<ResourceLocation, Double> anchors(List<ResourceLocation> representatives) {
        Map<ResourceLocation, Double> result = new HashMap<>();
        for (ResourceLocation id : representatives) {
            result.put(id, 1.0);
        }
        return result;
    }

    public static List<Edge> edgesFrom(List<Edge> raw) {
        return new ArrayList<>(raw);
    }

    public record Edge(ResourceLocation output, int outputCount,
                       List<ResourceLocation> inputs, double retention) {
    }
}
