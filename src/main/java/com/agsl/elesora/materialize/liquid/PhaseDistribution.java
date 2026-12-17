package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class PhaseDistribution {
    private static final double EPSILON = 1.0e-12;

    public record Phase(double polarity, Map<CompositionData, Double> amounts,
                        double moles, double volume, double density) {
        public Phase {
            Map<String, CompositionData> sorted = new TreeMap<>();
            for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
                if (entry.getKey() != null && entry.getValue() > 0.0) {
                    sorted.put(entry.getKey().displayOrderKey(), entry.getKey());
                }
            }
            Map<CompositionData, Double> ordered = new LinkedHashMap<>();
            for (CompositionData species : sorted.values()) {
                ordered.put(species, amounts.get(species));
            }
            amounts = Collections.unmodifiableMap(ordered);
        }

        public String signature() {
            return amounts.keySet().stream().map(CompositionData::canonicalKey)
                    .reduce((first, second) -> first + "," + second).orElse("");
        }
    }

    public record Result(List<Phase> phases) {
        public Map<CompositionData, Double> totals() {
            Map<CompositionData, Double> totals = new LinkedHashMap<>();
            for (Phase phase : phases) {
                for (Map.Entry<CompositionData, Double> entry : phase.amounts().entrySet()) {
                    totals.merge(entry.getKey(), entry.getValue(), Double::sum);
                }
            }
            return Collections.unmodifiableMap(totals);
        }

        public double totalVolume() {
            double volume = 0.0;
            for (Phase phase : phases) {
                volume += phase.volume();
            }
            return volume;
        }

        public double totalMoles() {
            double moles = 0.0;
            for (Phase phase : phases) {
                moles += phase.moles();
            }
            return moles;
        }
    }

    private PhaseDistribution() {
    }

    public static Result of(ElementTable table, ContentCell cell) {
        if (table == null || cell == null || cell.empty()) {
            return new Result(List.of());
        }
        if (cell.moles().size() == 1) {
            return new Result(List.of(single(table, cell)));
        }
        ExtractionRules rules = ExtractionRules.Holder.get();
        Map<CompositionData, Double> media = new LinkedHashMap<>();
        double threshold = cell.totalMoles() * rules.mediumFraction();
        cell.moles().forEach((species, amount) -> {
            if (amount >= threshold) {
                media.put(species, amount);
            }
        });
        if (media.size() < 2) {
            media.putAll(cell.moles());
        }
        List<List<CompositionData>> groups = LiquidLayers.groupMedia(table, media);
        if (groups.size() < 2) {
            return new Result(List.of(single(table, cell)));
        }
        List<Map<CompositionData, Double>> portions = new ArrayList<>();
        List<Medium> solvents = new ArrayList<>();
        for (List<CompositionData> group : groups) {
            Map<CompositionData, Double> amounts = new LinkedHashMap<>();
            for (CompositionData medium : group) {
                amounts.put(medium, media.get(medium));
            }
            solvents.add(new Medium(Solubility.mixedPolarity(table, amounts),
                    new LinkedHashMap<>(amounts), measure(table, amounts).volume()));
            portions.add(amounts);
        }
        for (var entry : cell.moles().entrySet()) {
            if (!media.containsKey(entry.getKey())) {
                distribute(table, entry.getKey(), entry.getValue(), cell.temperature(),
                        rules.distributionExponent(), solvents, portions);
            }
        }
        List<Measure> measures = portions.stream().map(part -> measure(table, part)).toList();
        double totalWeight = measures.stream().mapToDouble(Measure::volume).sum();
        List<Phase> phases = new ArrayList<>();
        for (int i = 0; i < portions.size(); i++) {
            Map<CompositionData, Double> amounts = portions.get(i);
            double moles = moles(amounts);
            Measure measure = measures.get(i);
            double volume = LiquidLayers.layerVolume(measure.volume(), totalWeight, cell.volume(),
                    moles, cell.totalMoles());
            phases.add(new Phase(solvents.get(i).polarity(), amounts, moles, volume, measure.density()));
        }
        phases.sort(Comparator.comparingDouble(Phase::density).reversed()
                .thenComparingDouble(Phase::polarity).thenComparing(Phase::signature));
        return new Result(List.copyOf(phases));
    }

    private static Phase single(ElementTable table, ContentCell cell) {
        double moles = cell.totalMoles();
        return new Phase(Solubility.mixedPolarity(table, cell.moles()), cell.moles(), moles,
                cell.volume(), measure(table, cell.moles()).density());
    }

    private record Medium(double polarity, Map<CompositionData, Double> amounts, double weight) {
    }

    private static void distribute(ElementTable table, CompositionData species, double amount,
                                   double temperature, double exponent, List<Medium> solvents,
                                   List<Map<CompositionData, Double>> portions) {
        double[] weights = new double[solvents.size()];
        double maximum = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < weights.length; i++) {
            Medium medium = solvents.get(i);
            double solubility = Solubility.of(table, species, temperature, medium.polarity());
            double activity = Solubility.activityCoefficient(table, medium.amounts(), species, temperature);
            double affinity = solubility / Math.max(EPSILON, activity);
            weights[i] = Math.log(Math.max(EPSILON, medium.weight()))
                    + exponent * Math.log(Math.max(EPSILON, affinity));
            maximum = Math.max(maximum, weights[i]);
        }
        double total = 0.0;
        for (int i = 0; i < weights.length; i++) {
            weights[i] = Math.exp(weights[i] - maximum);
            total += weights[i];
        }
        double left = amount;
        for (int i = 0; i < weights.length; i++) {
            double part = i == weights.length - 1 ? left : Math.min(left, amount * (weights[i] / total));
            if (part > 0.0) {
                portions.get(i).put(species, part);
                left -= part;
            }
        }
    }

    private static double moles(Map<CompositionData, Double> amounts) {
        double moles = 0.0;
        for (double amount : amounts.values()) {
            moles += amount;
        }
        return moles;
    }

    private record Measure(double volume, double density) {
    }

    private static Measure measure(ElementTable table, Map<CompositionData, Double> amounts) {
        double volume = 0.0;
        double mass = 0.0;
        for (var entry : amounts.entrySet()) {
            double weight = LiquidLayers.volumeWeight(table, entry.getKey(), entry.getValue());
            volume += weight;
            mass += weight * LiquidLayers.density(table, entry.getKey());
        }
        return new Measure(volume, volume > 0.0 ? mass / volume : 0.0);
    }
}
