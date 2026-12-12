package com.agsl.elesora.binding;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

public record AxisMap(Map<String, Map<String, Double>> axes, double mdlPerAtom) {
    public static final Codec<AxisMap> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.DOUBLE))
                    .fieldOf("axes").forGetter(AxisMap::axes),
            Codec.DOUBLE.optionalFieldOf("mdl_per_atom", 0.1).forGetter(AxisMap::mdlPerAtom)
    ).apply(instance, AxisMap::new));

    public static final AxisMap EMPTY = new AxisMap(Map.of(), 0.1);

    public Map<String, Double> ratios(Map<String, Double> features) {
        Map<String, Double> ratios = new TreeMap<>();
        for (Map.Entry<String, Map<String, Double>> axis : axes.entrySet()) {
            double weighted = 0.0;
            double total = 0.0;
            for (String feature : new TreeSet<>(axis.getValue().keySet())) {
                double weight = axis.getValue().get(feature);
                weighted += weight * features.getOrDefault(feature, 0.0);
                total += weight;
            }
            if (total > 0.0) {
                ratios.put(axis.getKey(), Math.max(0.0, Math.min(1.0, weighted / total)));
            }
        }
        return Collections.unmodifiableMap(ratios);
    }

    public Map<String, Double> project(Map<String, Double> features, ElementTable table) {
        Map<String, Double> targets = new TreeMap<>();
        for (Map.Entry<String, Map<String, Double>> axis : axes.entrySet()) {
            double[] range = rangeOf(table, axis.getKey());
            if (range == null) {
                continue;
            }
            double weighted = 0.0;
            double total = 0.0;
            for (String feature : new TreeSet<>(axis.getValue().keySet())) {
                double weight = axis.getValue().get(feature);
                weighted += weight * features.getOrDefault(feature, 0.0);
                total += weight;
            }
            double ratio = total <= 0.0 ? 0.0 : Math.max(0.0, Math.min(1.0, weighted / total));
            targets.put(axis.getKey(), range[0] + (range[1] - range[0]) * ratio);
        }
        return Collections.unmodifiableMap(targets);
    }

    private static double[] rangeOf(ElementTable table, String axis) {
        if (table == null || table.elements().isEmpty()) {
            return null;
        }
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (Element element : table.elements()) {
            double value = valueOf(element, axis);
            low = Math.min(low, value);
            high = Math.max(high, value);
        }
        return low > high ? null : new double[]{low, high};
    }

    private static double valueOf(Element element, String axis) {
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
