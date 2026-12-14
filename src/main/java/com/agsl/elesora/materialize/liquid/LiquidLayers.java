package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Config;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LiquidLayers {
    public static final int DEFAULT_SPECIES_BUDGET = 24;

    public record Layer(List<CompositionData> species, Map<CompositionData, Double> amounts,
                        double moles, double volume, double density) {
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
        List<CompositionData> keys = selectSpecies(cell.moles(), speciesBudget());
        int[] parent = new int[keys.size()];
        for (int index = 0; index < parent.length; index++) {
            parent[index] = index;
        }
        for (int left = 0; left < keys.size(); left++) {
            for (int right = left + 1; right < keys.size(); right++) {
                if (miscible(table, keys.get(left), keys.get(right))) {
                    union(parent, left, right);
                }
            }
        }
        Map<Integer, List<CompositionData>> grouped = new LinkedHashMap<>();
        for (int index = 0; index < keys.size(); index++) {
            grouped.computeIfAbsent(find(parent, index), ignored -> new ArrayList<>())
                    .add(keys.get(index));
        }
        for (CompositionData species : all) {
            if (keys.contains(species)) {
                continue;
            }
            int nearest = nearestGroup(table, keys, grouped, species);
            if (nearest < 0) {
                continue;
            }
            grouped.get(nearest).add(species);
        }
        List<List<CompositionData>> groups = splitByDensitySpread(table, grouped);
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
            layers.add(new Layer(List.copyOf(amounts.keySet()), Map.copyOf(amounts), moles,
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

    private static int nearestGroup(ElementTable table, List<CompositionData> keys,
                                    Map<Integer, List<CompositionData>> grouped,
                                    CompositionData species) {
        int nearest = -1;
        double best = Double.MAX_VALUE;
        for (Map.Entry<Integer, List<CompositionData>> entry : grouped.entrySet()) {
            for (CompositionData member : entry.getValue()) {
                double gap = Math.abs(density(table, member) - density(table, species));
                if (gap < best) {
                    best = gap;
                    nearest = entry.getKey();
                }
            }
        }
        return nearest;
    }

    private static List<List<CompositionData>> splitByDensitySpread(
            ElementTable table, Map<Integer, List<CompositionData>> grouped) {
        double gap = FluidRules.get().mixing().densityGap();
        List<List<CompositionData>> result = new ArrayList<>(grouped.size());
        for (List<CompositionData> group : grouped.values()) {
            List<CompositionData> sorted = new ArrayList<>(group);
            sorted.sort((first, second) -> {
                int byDensity = Double.compare(density(table, first), density(table, second));
                return byDensity != 0 ? byDensity : first.formula().compareTo(second.formula());
            });
            List<CompositionData> current = new ArrayList<>();
            double base = Double.NaN;
            for (CompositionData species : sorted) {
                double value = density(table, species);
                if (!current.isEmpty() && value - base > gap) {
                    result.add(List.copyOf(current));
                    current = new ArrayList<>();
                }
                if (current.isEmpty()) {
                    base = value;
                }
                current.add(species);
            }
            if (!current.isEmpty()) {
                result.add(List.copyOf(current));
            }
        }
        return result;
    }

    public static boolean miscible(ElementTable table, CompositionData first,
                                   CompositionData second) {
        if (first.equals(second)) {
            return true;
        }
        double gap = Math.abs(density(table, first) - density(table, second));
        return gap <= FluidRules.get().mixing().densityGap();
    }

    public static double density(ElementTable table, CompositionData species) {
        return LiquidProperties.of(table, species.counts()).density();
    }

    private static int find(int[] parent, int value) {
        int root = value;
        while (parent[root] != root) {
            root = parent[root];
        }
        while (parent[value] != value) {
            int next = parent[value];
            parent[value] = root;
            value = next;
        }
        return root;
    }

    private static void union(int[] parent, int first, int second) {
        int left = find(parent, first);
        int right = find(parent, second);
        if (left != right) {
            parent[right] = left;
        }
    }
}
