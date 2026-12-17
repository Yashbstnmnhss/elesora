package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Config;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LiquidLayers {
    public static final int DEFAULT_SPECIES_BUDGET = 24;

    public record Layer(List<CompositionData> species, Map<CompositionData, Double> amounts,
                        double moles, double volume, double density) {
        public Layer {
            Map<String, CompositionData> sorted = new TreeMap<>();
            for (CompositionData entry : amounts.keySet()) {
                if (entry != null && amounts.getOrDefault(entry, 0.0) > 0.0) {
                    sorted.put(entry.displayOrderKey(), entry);
                }
            }
            Map<CompositionData, Double> ordered = new LinkedHashMap<>();
            for (CompositionData entry : sorted.values()) {
                ordered.put(entry, amounts.get(entry));
            }
            amounts = Collections.unmodifiableMap(ordered);
            species = List.copyOf(ordered.keySet());
        }
    }

    private LiquidLayers() {
    }

    static int speciesBudget() {
        try {
            return Config.LIQUID_SPECIES_BUDGET.get();
        } catch (IllegalStateException error) {
            return DEFAULT_SPECIES_BUDGET;
        }
    }

    public static List<Layer> of(ElementTable table, ContentCell cell) {
        if (table == null || cell == null || cell.empty()) {
            return List.of();
        }
        return PhaseDistribution.of(table, cell).phases().stream()
                .map(phase -> new Layer(List.copyOf(phase.amounts().keySet()), phase.amounts(),
                        phase.moles(), phase.volume(), phase.density()))
                .toList();
    }

    static List<List<CompositionData>> groupMedia(ElementTable table, Map<CompositionData, Double> media) {
        List<CompositionData> keys = new ArrayList<>(selectSpecies(media, speciesBudget()));
        keys.sort(Comparator.comparing(CompositionData::canonicalKey));
        Map<Integer, List<CompositionData>> grouped = new LinkedHashMap<>();
        int nextGroup = 0;
        for (CompositionData species : keys) {
            Integer match = compatibleGroup(table, grouped, species);
            if (match == null) {
                grouped.put(nextGroup++, new ArrayList<>(List.of(species)));
            } else {
                grouped.get(match).add(species);
            }
        }
        for (CompositionData species : media.keySet()) {
            if (keys.contains(species)) {
                continue;
            }
            int nearest = nearestCompatibleGroup(table, grouped, species);
            if (nearest < 0) {
                grouped.put(nextGroup++, new ArrayList<>(List.of(species)));
            } else {
                grouped.get(nearest).add(species);
            }
        }
        return List.copyOf(grouped.values());
    }

    static List<CompositionData> selectSpecies(Map<CompositionData, Double> moles, int budget) {
        List<CompositionData> keys = new ArrayList<>(moles.keySet());
        int limit = Math.max(1, budget);
        if (keys.size() <= limit) {
            return keys;
        }
        keys.sort((first, second) -> {
            int byMoles = Double.compare(moles.getOrDefault(second, 0.0),
                    moles.getOrDefault(first, 0.0));
            return byMoles != 0 ? byMoles : first.formula().compareTo(second.formula());
        });
        return new ArrayList<>(keys.subList(0, limit));
    }

    static double layerVolume(double layerWeight, double totalWeight, double cellVolume,
                              double layerMoles, double totalMoles) {
        if (totalWeight > 0.0 && layerWeight > 0.0) {
            return cellVolume * layerWeight / totalWeight;
        }
        if (totalMoles > 0.0) {
            return cellVolume * layerMoles / totalMoles;
        }
        return 0.0;
    }

    private static Integer compatibleGroup(ElementTable table,
                                           Map<Integer, List<CompositionData>> grouped,
                                           CompositionData species) {
        for (Map.Entry<Integer, List<CompositionData>> entry : grouped.entrySet()) {
            boolean compatible = true;
            for (CompositionData member : entry.getValue()) {
                if (!miscible(table, member, species)) {
                    compatible = false;
                    break;
                }
            }
            if (compatible) {
                return entry.getKey();
            }
        }
        return null;
    }

    private static int nearestCompatibleGroup(ElementTable table,
                                              Map<Integer, List<CompositionData>> grouped,
                                              CompositionData species) {
        int nearest = -1;
        double best = Double.MAX_VALUE;
        for (Map.Entry<Integer, List<CompositionData>> entry : grouped.entrySet()) {
            boolean compatible = true;
            double closest = Double.MAX_VALUE;
            for (CompositionData member : entry.getValue()) {
                if (!miscible(table, member, species)) {
                    compatible = false;
                    break;
                }
                double gap = Math.abs(Solubility.polarityOf(table, member)
                        - Solubility.polarityOf(table, species));
                if (gap < closest) {
                    closest = gap;
                }
            }
            if (compatible && closest < best) {
                best = closest;
                nearest = entry.getKey();
            }
        }
        return nearest;
    }

    public static boolean miscible(ElementTable table, CompositionData first,
                                   CompositionData second) {
        if (first.equals(second)) {
            return true;
        }
        double gap = Math.abs(Solubility.polarityOf(table, first)
                - Solubility.polarityOf(table, second));
        return gap <= FluidRules.get().mixing().polarityGap();
    }

    public static double density(ElementTable table, CompositionData species) {
        return LiquidProperties.of(table, species.counts()).density();
    }

    static double volumeWeight(ElementTable table, CompositionData species, double moles) {
        double concentration = ContentCell.molesPerVolume(table, species);
        return concentration > 0.0 ? moles / concentration : moles;
    }

    public static Map<CompositionData, Double> volumeShares(ElementTable table, ContentCell cell) {
        Map<CompositionData, Double> shares = new LinkedHashMap<>();
        if (cell == null || cell.empty()) {
            return shares;
        }
        double total = 0.0;
        for (var entry : cell.moles().entrySet()) {
            double weight = volumeWeight(table, entry.getKey(), entry.getValue());
            shares.put(entry.getKey(), weight);
            total += weight;
        }
        double sum = total;
        shares.replaceAll((key, value) -> value / sum);
        return shares;
    }

    public static double volumeShare(ElementTable table, ContentCell cell, CompositionData species) {
        return volumeShares(table, cell).getOrDefault(species, 0.0);
    }
}
