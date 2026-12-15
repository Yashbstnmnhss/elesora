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
                    sorted.put(entry.canonicalKey(), entry);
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
        List<CompositionData> all = new ArrayList<>(cell.moles().keySet());
        double total = cell.totalMoles();
        if (total <= 0.0) {
            return List.of();
        }
        List<CompositionData> keys = new ArrayList<>(selectSpecies(cell.moles(), speciesBudget()));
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
        for (CompositionData species : all) {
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
        List<List<CompositionData>> groups = new ArrayList<>(grouped.values());
        double totalMass = 0.0;
        for (CompositionData species : all) {
            totalMass += cell.moles().getOrDefault(species, 0.0) * density(table, species);
        }
        List<Layer> layers = new ArrayList<>(groups.size());
        for (List<CompositionData> group : groups) {
            double moles = 0.0;
            double weighted = 0.0;
            Map<CompositionData, Double> amounts = new LinkedHashMap<>();
            for (CompositionData species : group) {
                double amount = cell.moles().getOrDefault(species, 0.0);
                if (amount <= 1.0e-9) {
                    continue;
                }
                amounts.put(species, amount);
                moles += amount;
                weighted += amount * density(table, species);
            }
            if (moles <= 0.0) {
                continue;
            }
            double density = weighted / moles;
            layers.add(new Layer(List.copyOf(amounts.keySet()), amounts, moles,
                    layerVolume(weighted, totalMass, cell.volume(), moles, total), density));
        }
        layers.sort((first, second) -> {
            int order = Double.compare(second.density(), first.density());
            return order != 0 ? order : first.species().toString()
                    .compareTo(second.species().toString());
        });
        return List.copyOf(layers);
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

    static double layerVolume(double layerMass, double totalMass, double cellVolume,
                              double layerMoles, double totalMoles) {
        if (totalMass > 0.0 && layerMass > 0.0) {
            return cellVolume * layerMass / totalMass;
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

    public static Map<CompositionData, Double> volumeShares(ElementTable table, ContentCell cell) {
        Map<CompositionData, Double> shares = new LinkedHashMap<>();
        if (cell == null || cell.empty()) {
            return shares;
        }
        for (CompositionData species : cell.moles().keySet()) {
            shares.put(species, volumeShare(table, cell, species));
        }
        return shares;
    }

    public static double volumeShare(ElementTable table, ContentCell cell, CompositionData species) {
        double totalMoles = Math.max(1.0e-9, cell.totalMoles());
        if (table == null) {
            return cell.moles().getOrDefault(species, 0.0) / totalMoles;
        }
        double totalMass = 0.0;
        double speciesMass = 0.0;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            double mass = entry.getValue() * density(table, entry.getKey());
            totalMass += mass;
            if (entry.getKey().equals(species)) {
                speciesMass = mass;
            }
        }
        if (totalMass <= 1.0e-12) {
            return cell.moles().getOrDefault(species, 0.0) / totalMoles;
        }
        return speciesMass / totalMass;
    }

}
