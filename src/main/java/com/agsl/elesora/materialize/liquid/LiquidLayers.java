package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LiquidLayers {
    public record Layer(List<CompositionData> species, Map<CompositionData, Double> amounts,
                        double moles, double volume, double density) {
    }

    private LiquidLayers() {
    }

    public static List<Layer> of(ElementTable table, ContentCell cell) {
        if (table == null || cell == null || cell.empty()) {
            return List.of();
        }
        List<CompositionData> keys = new ArrayList<>(cell.moles().keySet());
        double total = cell.totalMoles();
        if (total <= 0.0) {
            return List.of();
        }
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
        Map<Integer, List<CompositionData>> groups = new LinkedHashMap<>();
        for (int index = 0; index < keys.size(); index++) {
            groups.computeIfAbsent(find(parent, index), ignored -> new ArrayList<>())
                    .add(keys.get(index));
        }
        List<Layer> layers = new ArrayList<>(groups.size());
        for (List<CompositionData> group : groups.values()) {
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
            double density = moles <= 0.0 ? 0.0 : weighted / moles;
            layers.add(new Layer(List.copyOf(amounts.keySet()), Map.copyOf(amounts), moles,
                    cell.volume() * moles / total, density));
        }
        layers.sort((first, second) -> {
            int order = Double.compare(second.density(), first.density());
            return order != 0 ? order : first.species().toString()
                    .compareTo(second.species().toString());
        });
        return List.copyOf(layers);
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
