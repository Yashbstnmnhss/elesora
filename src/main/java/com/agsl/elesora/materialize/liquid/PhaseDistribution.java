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
                if (entry.getKey() != null && entry.getValue() > EPSILON) {
                    sorted.put(entry.getKey().canonicalKey(), entry.getKey());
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
        Map<CompositionData, Double> fractions = cell.fractions();
        if (fractions.size() < 2) {
            return new Result(List.of(single(table, cell)));
        }
        ExtractionRules rules = ExtractionRules.Holder.get();
        List<CompositionData> media = media(fractions, rules.mediumFraction());
        if (media.size() < 2) {
            return new Result(List.of(single(table, cell)));
        }
        double polarityA = Solubility.polarityOf(table, media.get(0));
        double polarityB = Solubility.polarityOf(table, media.get(1));
        if (Math.abs(polarityA - polarityB) <= FluidRules.get().mixing().polarityGap()) {
            return new Result(List.of(single(table, cell)));
        }
        double temperature = cell.temperature();
        Map<CompositionData, Double> first = new LinkedHashMap<>();
        Map<CompositionData, Double> second = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : fractions.entrySet()) {
            CompositionData species = entry.getKey();
            double amount = cell.moles().getOrDefault(species, 0.0);
            if (amount <= EPSILON) {
                continue;
            }
            double share = fraction(affinity(table, species, temperature, polarityA, media.get(0)),
                    affinity(table, species, temperature, polarityB, media.get(1)),
                    rules.distributionExponent());
            double amountA = amount * share;
            double amountB = amount - amountA;
            if (amountA > EPSILON) {
                first.put(species, amountA);
            }
            if (amountB > EPSILON) {
                second.put(species, amountB);
            }
        }
        double molesA = moles(first);
        double molesB = moles(second);
        if (molesA <= EPSILON || molesB <= EPSILON) {
            return new Result(List.of(single(table, cell)));
        }
        double massA = mass(table, first);
        double massB = mass(table, second);
        double totalMass = massA + massB;
        double volumeA = totalMass > EPSILON
                ? cell.volume() * massA / totalMass
                : cell.volume() * molesA / (molesA + molesB);
        double volumeB = cell.volume() - volumeA;
        Phase phaseA = new Phase(polarityA, first, molesA, volumeA, massA / molesA);
        Phase phaseB = new Phase(polarityB, second, molesB, volumeB, massB / molesB);
        List<Phase> phases = new ArrayList<>(List.of(phaseA, phaseB));
        phases.sort(Comparator.comparingDouble(Phase::density).reversed()
                .thenComparingDouble(Phase::polarity)
                .thenComparing(Phase::signature));
        return new Result(List.copyOf(phases));
    }

    private static Phase single(ElementTable table, ContentCell cell) {
        double mass = mass(table, cell.moles());
        double moles = cell.totalMoles();
        return new Phase(Solubility.mixedPolarity(table, cell.moles()), cell.moles(), moles,
                cell.volume(), moles > EPSILON ? mass / moles : 0.0);
    }

    private static List<CompositionData> media(Map<CompositionData, Double> fractions,
                                               double threshold) {
        List<Map.Entry<CompositionData, Double>> sorted = new ArrayList<>(fractions.entrySet());
        sorted.sort(Comparator.comparingDouble(Map.Entry<CompositionData, Double>::getValue)
                .reversed().thenComparing(entry -> entry.getKey().canonicalKey()));
        List<CompositionData> high = new ArrayList<>();
        for (Map.Entry<CompositionData, Double> entry : sorted) {
            if (entry.getValue() >= threshold) {
                high.add(entry.getKey());
            }
        }
        if (high.size() >= 2) {
            return List.copyOf(high.subList(0, 2));
        }
        List<CompositionData> fallback = new ArrayList<>();
        for (Map.Entry<CompositionData, Double> entry : sorted.subList(0, Math.min(2, sorted.size()))) {
            fallback.add(entry.getKey());
        }
        return List.copyOf(fallback);
    }

    private static double affinity(ElementTable table, CompositionData species, double temperature,
                                   double polarity, CompositionData medium) {
        double solubility = Solubility.of(table, species, temperature, polarity);
        double activity = Solubility.activityCoefficient(table, Map.of(medium, 1.0), species,
                temperature);
        return solubility / Math.max(EPSILON, activity);
    }

    private static double fraction(double first, double second, double exponent) {
        if (!(first > 0.0) && !(second > 0.0)) {
            return 0.5;
        }
        if (!(first > 0.0)) {
            return 0.0;
        }
        if (!(second > 0.0)) {
            return 1.0;
        }
        double difference = exponent * (Math.log(second) - Math.log(first));
        if (difference > 700.0) {
            return 0.0;
        }
        if (difference < -700.0) {
            return 1.0;
        }
        return 1.0 / (1.0 + Math.exp(difference));
    }

    private static double moles(Map<CompositionData, Double> amounts) {
        double moles = 0.0;
        for (double amount : amounts.values()) {
            moles += amount;
        }
        return moles;
    }

    private static double mass(ElementTable table, Map<CompositionData, Double> amounts) {
        double mass = 0.0;
        for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
            mass += entry.getValue() * LiquidLayers.density(table, entry.getKey());
        }
        return mass;
    }
}
