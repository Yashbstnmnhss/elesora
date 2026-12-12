package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

public final class FeatureAllocator {
    private static final int MAX_ATOMS = 8;

    private FeatureAllocator() {
    }

    public static Optional<List<ElementCount>> allocate(ElementTable table, Map<String, Double> features) {
        if (table == null || table.elements().isEmpty() || features.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Double> ratios = AxisMapHolder.get().ratios(features);
        if (ratios.isEmpty()) {
            return Optional.empty();
        }
        List<Map.Entry<String, Double>> ranked = new ArrayList<>(ratios.entrySet());
        ranked.sort(Comparator.comparingDouble(
                entry -> -Math.abs(entry.getValue() - 0.5)));
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        int maxAtoms = Coefficients.count("atoms_max", null, MAX_ATOMS);
        int axesLimit = Coefficients.count("allocation_axes", null, 3);
        double scale = Coefficients.value("allocation_scale", null, 3.0);
        int atoms = 0;
        int usedAxes = 0;
        for (Map.Entry<String, Double> ratio : ranked) {
            if (atoms >= maxAtoms || usedAxes >= axesLimit) {
                break;
            }
            int index = pick(table, ratio.getKey(), ratio.getValue());
            if (index < 0) {
                continue;
            }
            int count = 1 + (int) Math.round(ratio.getValue() * scale);
            count = Math.min(count, maxAtoms - atoms);
            if (count <= 0) {
                break;
            }
            counts.merge(index, count, Integer::sum);
            atoms += count;
            usedAxes++;
        }
        if (counts.isEmpty()) {
            return Optional.empty();
        }
        List<ElementCount> composition = new ArrayList<>();
        List<Map.Entry<Integer, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort(Map.Entry.comparingByKey());
        for (Map.Entry<Integer, Integer> entry : entries) {
            composition.add(new ElementCount(entry.getKey(), entry.getValue()));
        }
        return Optional.of(List.copyOf(composition));
    }

    public static int pickElement(ElementTable table, String axis, double ratio) {
        return pick(table, axis, ratio);
    }

    private static int pick(ElementTable table, String axis, double ratio) {
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (Element element : table.elements()) {
            double coordinate = coordinate(element, axis);
            low = Math.min(low, coordinate);
            high = Math.max(high, coordinate);
        }
        if (low > high) {
            return -1;
        }
        double target = low + (high - low) * Math.max(0.0, Math.min(1.0, ratio));
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (Element element : table.elements()) {
            double distance = Math.abs(coordinate(element, axis) - target);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = element.index();
            }
        }
        return best;
    }

    private static double coordinate(Element element, String axis) {
        return switch (axis.toLowerCase(Locale.ROOT)) {
            case "cohesion" -> element.cohesion();
            case "reactivity" -> element.reactivity();
            case "energy" -> element.energy();
            case "affinity" -> element.affinity();
            case "valence" -> element.valence();
            default -> 0.0;
        };
    }
}
