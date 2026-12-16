package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.*;

public final class Solubility {
    private Solubility() {
    }

    public static boolean accepts(ElementTable table, Map<CompositionData, Double> amounts,
                                  CompositionData solute, double temperature) {
        Map<CompositionData, Double> solvent = new LinkedHashMap<>();
        double total = 0.0;
        double dissolved = 0.0;
        for (var entry : amounts.entrySet()) {
            total += entry.getValue();
            if (entry.getKey().counts().equals(solute.counts())) {
                dissolved += entry.getValue();
            } else {
                solvent.put(entry.getKey(), entry.getValue());
            }
        }
        if (solvent.isEmpty() || total <= 0.0) {
            return false;
        }
        double limit = of(table, solute, temperature, mixedPolarity(table, solvent));
        double activity = activityCoefficient(table, amounts, solute, temperature);
        return dissolved * activity <= total * limit;
    }

    public static double of(ElementTable table, CompositionData species, double temperature,
                            double mediumPolarity) {
        if (table == null || species == null || species.empty()) {
            return 0.0;
        }
        return of(ReservoirRules.Holder.get().solubility(),
                CompoundMetrics.of(table, species.counts()), temperature, mediumPolarity);
    }

    public static double of(ReservoirRules.Solubility rules, CompoundMetrics metrics,
                            double temperature, double mediumPolarity) {
        if (rules == null || metrics == null) {
            return 0.0;
        }
        double kelvin = Math.max(1.0, temperature);
        double polarity = polarityOf(rules, metrics);
        double mismatch = Math.abs(polarity - clamp(mediumPolarity));
        double penalty = rules.polarityWeight() * mismatch
                + rules.cohesionWeight() * Math.max(0.0, metrics.cohesion());
        double exponent = -penalty / (Math.max(1.0e-9, rules.gasConstant()) * kelvin);
        return Math.max(0.0, rules.base() * Math.exp(exponent));
    }

    public static double polarityOf(ElementTable table, CompositionData species) {
        if (table == null || species == null || species.empty()) {
            return 0.0;
        }
        ReservoirRules.Solubility rules = ReservoirRules.Holder.get().solubility();
        return polarityOf(rules, CompoundMetrics.of(table, species.counts()));
    }

    public static double polarityOf(ReservoirRules.Solubility rules,
                                    CompoundMetrics metrics) {
        if (rules == null || metrics == null) {
            return 0.0;
        }
        return Math.tanh(metrics.polarity() / Math.max(1.0e-9, rules.polarityScale()));
    }

    public static double mediumPolarity(ElementTable table, CompositionData solvent,
                                        double target) {
        return mediumPolarity(table, solvent == null || solvent.empty()
                ? Map.of() : Map.of(solvent, 1.0), target);
    }

    public static double mediumPolarity(ElementTable table,
                                        Map<CompositionData, Double> species,
                                        double target) {
        double wanted = clamp(target);
        if (table == null || species == null || species.isEmpty()) {
            return wanted;
        }
        return clamp(0.5 * (mixedPolarity(table, species) + wanted));
    }

    public static double mixedPolarity(ElementTable table,
                                       Map<CompositionData, Double> species) {
        if (table == null || species == null || species.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        double weighted = 0.0;
        for (Map.Entry<CompositionData, Double> entry : species.entrySet()) {
            double fraction = Math.max(0.0, entry.getValue());
            total += fraction;
            weighted += fraction * polarityOf(table, entry.getKey());
        }
        return total <= 1.0e-9 ? 0.0 : weighted / total;
    }

    public static double interaction(ElementTable table, CompositionData first,
                                     CompositionData second, double temperature) {
        return interaction(ReservoirRules.Holder.get().solubility(), table, first, second,
                temperature);
    }

    public static double interaction(ReservoirRules.Solubility rules, ElementTable table,
                                     CompositionData first, CompositionData second,
                                     double temperature) {
        if (rules == null || table == null || first == null || second == null) {
            return 0.0;
        }
        for (ReservoirRules.Solubility.Pair pair : rules.pairs()) {
            if (matches(pair, first, second, table)) {
                return chiAt(rules, pair.chi(), temperature);
            }
        }
        ReservoirRules.Solubility.Hildebrand hildebrand = rules.hildebrand();
        if (hildebrand.molarVolume() > 0.0) {
            double difference = delta(hildebrand, table, first) - delta(hildebrand, table, second);
            double kelvin = Math.max(1.0, temperature);
            return hildebrand.molarVolume() * difference * difference
                    / (Math.max(1.0e-9, rules.gasConstant()) * kelvin);
        }
        double difference = polarityOf(rules, CompoundMetrics.of(table, first.counts()))
                - polarityOf(rules, CompoundMetrics.of(table, second.counts()));
        return chiAt(rules, rules.interaction() * difference * difference, temperature);
    }

    public static double delta(ElementTable table, CompositionData species) {
        return delta(ReservoirRules.Holder.get().solubility().hildebrand(), table, species);
    }

    public static double delta(ReservoirRules.Solubility.Hildebrand rules, ElementTable table,
                               CompositionData species) {
        if (rules == null || table == null || species == null || species.empty()) {
            return 0.0;
        }
        double weighted = 0.0;
        int total = 0;
        for (ElementCount count : species.counts()) {
            com.agsl.elesora.substance.element.Element element = table.at(count.elementIndex());
            weighted += count.count() * elementDelta(element);
            total += count.count();
        }
        return total <= 0 ? 0.0 : weighted / total;
    }

    public static double elementDelta(com.agsl.elesora.substance.element.Element element) {
        if (element == null) {
            return 0.0;
        }
        double cohesion = Math.max(0.0, element.cohesion());
        double energy = Math.max(0.0, element.energy());
        double molarMass = 10.0 + 2.0 * cohesion;
        return Math.sqrt(cohesion * energy / Math.max(1.0e-9, molarMass));
    }

    public static double chiAt(ReservoirRules.Solubility rules, double chi,
                               double temperature) {
        if (rules == null) {
            return chi;
        }
        double reference = Math.max(1.0, rules.chiTemperature());
        double kelvin = Math.max(1.0, temperature);
        return chi * (reference / kelvin) + chi * rules.chiEntropy();
    }

    public static double activityCoefficient(ElementTable table,
                                             Map<CompositionData, Double> mixture,
                                             CompositionData species, double temperature) {
        return activityCoefficient(ReservoirRules.Holder.get().solubility(), table, mixture,
                species, temperature);
    }

    public static double activityCoefficient(ReservoirRules.Solubility rules,
                                             ElementTable table,
                                             Map<CompositionData, Double> mixture,
                                             CompositionData species, double temperature) {
        if (table == null || mixture == null || mixture.isEmpty() || species == null) {
            return 1.0;
        }
        double total = 0.0;
        for (double fraction : mixture.values()) {
            total += Math.max(0.0, fraction);
        }
        if (total <= 1.0e-9) {
            return 1.0;
        }
        double exponent = 0.0;
        for (Map.Entry<CompositionData, Double> entry : mixture.entrySet()) {
            double fraction = Math.max(0.0, entry.getValue()) / total;
            exponent += interaction(rules, table, species, entry.getKey(), temperature)
                    * fraction * fraction;
        }
        if (rules.ternary() != 0.0) {
            exponent += rules.ternary() * ternaryCorrection(rules, table, mixture, total,
                    species);
        }
        return Math.exp(Math.min(50.0, Math.max(-50.0, exponent)));
    }

    private static double ternaryCorrection(ReservoirRules.Solubility rules, ElementTable table,
                                            Map<CompositionData, Double> mixture,
                                            double total, CompositionData species) {
        if (mixture.size() < 3) {
            return 0.0;
        }
        List<CompositionData> keys = new ArrayList<>(mixture.keySet());
        keys.sort(Comparator.comparing(CompositionData::toString));
        double pointPolarity = polarityOf(rules, CompoundMetrics.of(table, species.counts()));
        double correction = 0.0;
        for (int first = 0; first < keys.size(); first++) {
            CompositionData left = keys.get(first);
            if (left.equals(species)) {
                continue;
            }
            double leftFraction = Math.max(0.0, mixture.getOrDefault(left, 0.0)) / total;
            double leftPolarity = polarityOf(rules,
                    CompoundMetrics.of(table, left.counts()));
            for (int second = first + 1; second < keys.size(); second++) {
                CompositionData right = keys.get(second);
                if (right.equals(species)) {
                    continue;
                }
                double rightFraction = Math.max(0.0, mixture.getOrDefault(right, 0.0))
                        / total;
                double rightPolarity = polarityOf(rules,
                        CompoundMetrics.of(table, right.counts()));
                correction += (pointPolarity - leftPolarity) * (pointPolarity - rightPolarity)
                        * leftFraction * rightFraction;
            }
        }
        return correction;
    }

    public static double score(ElementTable table,
                               Map<CompositionData, Double> mixture,
                               CompositionData species, double temperature,
                               double mediumPolarity) {
        return score(ReservoirRules.Holder.get().solubility(), table, mixture, species,
                temperature, mediumPolarity);
    }

    public static double score(ReservoirRules.Solubility rules, ElementTable table,
                               Map<CompositionData, Double> mixture,
                               CompositionData species, double temperature,
                               double mediumPolarity) {
        if (table == null || mixture == null || species == null) {
            return 0.0;
        }
        double total = 0.0;
        for (double fraction : mixture.values()) {
            total += Math.max(0.0, fraction);
        }
        if (total <= 1.0e-9) {
            return 0.0;
        }
        double fraction = Math.max(0.0, mixture.getOrDefault(species, 0.0)) / total;
        double activity = activityCoefficient(rules, table, mixture, species, temperature);
        return fraction * of(rules, CompoundMetrics.of(table, species.counts()), temperature,
                mediumPolarity) / activity;
    }

    private static boolean matches(ReservoirRules.Solubility.Pair pair, CompositionData first,
                                   CompositionData second, ElementTable table) {
        if (!pair.firstKeys().isEmpty() && !pair.secondKeys().isEmpty()
                && resolvable(pair.firstKeys(), table)
                && resolvable(pair.secondKeys(), table)) {
            return matchesKeys(pair.firstKeys(), first, table)
                    && matchesKeys(pair.secondKeys(), second, table)
                    || matchesKeys(pair.firstKeys(), second, table)
                    && matchesKeys(pair.secondKeys(), first, table);
        }
        if (!pair.first().isEmpty() && !pair.second().isEmpty()) {
            List<ElementCount> left = canonical(first.counts());
            List<ElementCount> right = canonical(second.counts());
            List<ElementCount> pairLeft = canonical(pair.first());
            List<ElementCount> pairRight = canonical(pair.second());
            return pairLeft.equals(left) && pairRight.equals(right)
                    || pairLeft.equals(right) && pairRight.equals(left);
        }
        if (pair.firstFormula().isEmpty() || pair.secondFormula().isEmpty()) {
            return false;
        }
        String left = first.formula();
        String right = second.formula();
        return pair.firstFormula().equals(left) && pair.secondFormula().equals(right)
                || pair.firstFormula().equals(right) && pair.secondFormula().equals(left);
    }

    private static boolean resolvable(
            List<ReservoirRules.Solubility.SpeciesKey> keys, ElementTable table) {
        for (ReservoirRules.Solubility.SpeciesKey key : keys) {
            if (indicesOf(table, key.period(), key.group()).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesKeys(
            List<ReservoirRules.Solubility.SpeciesKey> keys, CompositionData species,
            ElementTable table) {
        List<ElementCount> entries = canonical(species.counts());
        if (entries.size() != keys.size()) {
            return false;
        }
        List<List<Integer>> candidates = new ArrayList<>();
        for (ReservoirRules.Solubility.SpeciesKey key : keys) {
            candidates.add(indicesOf(table, key.period(), key.group()));
        }
        int[] assigned = new int[entries.size()];
        Arrays.fill(assigned, -1);
        for (int key = 0; key < keys.size(); key++) {
            boolean[] visited = new boolean[entries.size()];
            if (!augment(key, keys, candidates, entries, assigned, visited)) {
                return false;
            }
        }
        return true;
    }

    private static boolean augment(int key,
                                   List<ReservoirRules.Solubility.SpeciesKey> keys,
                                   List<List<Integer>> candidates,
                                   List<ElementCount> entries, int[] assigned,
                                   boolean[] visited) {
        ReservoirRules.Solubility.SpeciesKey spec = keys.get(key);
        for (int entry = 0; entry < entries.size(); entry++) {
            if (visited[entry]) {
                continue;
            }
            ElementCount candidate = entries.get(entry);
            if (candidate.variantId() != spec.variant() || candidate.count() != spec.count()) {
                continue;
            }
            if (!candidates.get(key).contains(candidate.elementIndex())) {
                continue;
            }
            visited[entry] = true;
            if (assigned[entry] < 0
                    || augment(assigned[entry], keys, candidates, entries, assigned, visited)) {
                assigned[entry] = key;
                return true;
            }
        }
        return false;
    }

    private static List<Integer> indicesOf(ElementTable table, int period, int group) {
        List<Integer> indices = new ArrayList<>(1);
        if (table == null) {
            return indices;
        }
        for (int index = 0; index < table.elements().size(); index++) {
            com.agsl.elesora.substance.element.Element element = table.at(index);
            if (element.period() == period && element.group() == group) {
                indices.add(index);
            }
        }
        return indices;
    }

    static List<ElementCount> canonical(List<ElementCount> counts) {
        TreeMap<Integer, Integer> byVariant = new TreeMap<>();
        for (ElementCount count : counts) {
            if (count.count() <= 0) {
                continue;
            }
            int key = count.elementIndex() << 8 | count.variantId() & 0xFF;
            byVariant.merge(key, count.count(), Integer::sum);
        }
        List<ElementCount> merged = new ArrayList<>(byVariant.size());
        for (Map.Entry<Integer, Integer> entry : byVariant.entrySet()) {
            merged.add(new ElementCount(entry.getKey() >> 8, entry.getKey() & 0xFF,
                    entry.getValue()));
        }
        return List.copyOf(merged);
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
