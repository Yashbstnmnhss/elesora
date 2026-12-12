package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.compile.BindingSolver;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.resources.ResourceLocation;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.thermo.Phase;

public final class Operators {
    public static final String COMBINE = "combine";
    public static final String ELIMINATE = "eliminate";
    public static final String REACT = "react";
    public static final String RESHAPE = "reshape";

    public record Report(Map<String, Integer> operators, Map<String, Map<String, Integer>> stations,
                         List<String> deviations) {
    }

    private Operators() {
    }

    public static String prior(String station) {
        String path = station.contains(":") ? station.substring(station.indexOf(':') + 1) : station;
        return switch (path) {
            case "crafting", "crafting_shaped", "crafting_shapeless" -> COMBINE;
            case "smelting", "blasting", "smoking", "campfire_cooking" -> REACT;
            case "stonecutting" -> RESHAPE;
            case "smithing_transform", "smithing_trim" -> REACT;
            default -> COMBINE;
        };
    }

    public static Report classify() {
        Map<String, Integer> operators = new TreeMap<>();
        Map<String, Map<String, Integer>> stations = new LinkedHashMap<>();
        List<String> deviations = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<RecipeGraph.Edge>> entry : RecipeGraph.edges().entrySet()) {
            ResourceLocation output = entry.getKey();
            List<ElementCount> composition = CompositionStore.get(output);
            if (composition.isEmpty()) {
                continue;
            }
            RecipeGraph.Edge best = null;
            double bestDifference = Double.MAX_VALUE;
            for (RecipeGraph.Edge edge : entry.getValue()) {
                double difference = Math.abs(edge.slots().size() - 1);
                if (difference < bestDifference) {
                    bestDifference = difference;
                    best = edge;
                }
            }
            if (best == null) {
                continue;
            }
            String operator = classify(output, composition, best);
            operators.merge(operator, 1, Integer::sum);
            String station = best.type().replace("minecraft:", "");
            stations.computeIfAbsent(station, key -> new TreeMap<>()).merge(operator, 1, Integer::sum);
            String expected = prior(best.type());
            if (!expected.equals(operator) && deviations.size() < 6) {
                deviations.add(output.getPath() + " " + station + " wants " + expected + " got " + operator);
            }
        }
        return new Report(Map.copyOf(operators), Map.copyOf(stations), List.copyOf(deviations));
    }

    private static String classify(ResourceLocation output, List<ElementCount> composition, RecipeGraph.Edge edge) {
        Set<Integer> outSupport = new LinkedHashSet<>();
        for (ElementCount count : composition) {
            outSupport.add(count.elementIndex());
        }
        Set<Integer> inSupport = new LinkedHashSet<>();
        double inAtoms = 0.0;
        int slots = 0;
        for (RecipeGraph.Slot slot : edge.slots()) {
            double slotAtoms = 0.0;
            int seen = 0;
            for (ResourceLocation candidate : slot.candidates()) {
                List<ElementCount> candidateComposition = CompositionStore.get(candidate);
                if (candidateComposition.isEmpty()) {
                    continue;
                }
                int atoms = 0;
                for (ElementCount count : candidateComposition) {
                    inSupport.add(count.elementIndex());
                    atoms += count.count();
                }
                slotAtoms += atoms;
                seen++;
            }
            if (seen == 0) {
                continue;
            }
            slots++;
            inAtoms += slotAtoms / seen;
        }
        if (slots == 0) {
            return COMBINE;
        }
        double outAtoms = 0.0;
        for (ElementCount count : composition) {
            outAtoms += count.count();
        }
        boolean subset = inSupport.containsAll(outSupport);
        if (!subset) {
            return REACT;
        }
        if (slots == 1) {
            Phase outPhase = BindingSolver.resolve(output).phase();
            Phase inPhase = BindingSolver.resolve(edge.slots().get(0).candidates().get(0)).phase();
            if (outPhase != null && inPhase != null && outPhase != inPhase) {
                return REACT;
            }
            return outAtoms < inAtoms * 0.6 ? ELIMINATE : RESHAPE;
        }
        return inSupport.equals(outSupport) ? COMBINE : ELIMINATE;
    }
}
