package com.agsl.elesora.binding;

import com.agsl.elesora.container.PhaseEnvelope;
import com.agsl.elesora.container.PhaseEnvelopeHolder;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementMass;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class CompositionSolver {
    private static final int MAX_ATOMS = 6;
    private static final int PHASE_CANDIDATES = 64;
    private static final Map<String, Optional<List<ElementCount>>> CACHE = new ConcurrentHashMap<>();
    private static final Map<Long, List<List<ElementCount>>> CANDIDATES = new ConcurrentHashMap<>();
    private static final Map<String, Solved> SOLVED = new ConcurrentHashMap<>();
    private static final Map<String, List<ElementCount>> OVERRIDES = new ConcurrentHashMap<>();
    private static final Set<List<ElementCount>> DEMAND = ConcurrentHashMap.newKeySet();
    private static final Map<ResourceLocation, List<ElementCount>> FORCED = new ConcurrentHashMap<>();
    private static final AtomicLong PHASE_RELAXED = new AtomicLong();
    private static final AtomicLong RULES_STAMP = new AtomicLong();

    private CompositionSolver() {
    }

    public static void stampRules(long stamp) {
        RULES_STAMP.set(stamp);
    }

    static int cachedCount() {
        return CACHE.size();
    }

    public static Optional<List<ElementCount>> solve(ElementTable table, String familyKey) {
        return solve(table, familyKey, Map.of());
    }

    public static Optional<List<ElementCount>> solve(ElementTable table, String familyKey,
                                                     Map<String, Double> targets) {
        return solve(table, familyKey, targets, null);
    }

    public static Optional<List<ElementCount>> solve(ElementTable table, String familyKey,
                                                     Map<String, Double> targets, Phase phase) {
        return solve(table, familyKey, targets, phase, FormulaBias.NONE);
    }

    public static Optional<List<ElementCount>> solve(ElementTable table, String familyKey,
                                                     Map<String, Double> targets, Phase phase,
                                                     FormulaBias bias) {
        if (table == null || table.elements().isEmpty()) {
            return Optional.empty();
        }
        if (bias == null) {
            bias = FormulaBias.NONE;
        }
        PhaseEnvelope envelope = PhaseEnvelopeHolder.get();
        String key = table.seed() + ":" + RULES_STAMP.get() + ":" + familyKey + ":" + targets.hashCode()
                + ":" + (phase == null ? "-" : phase.name())
                + ":" + envelope.minTemperature() + "/" + envelope.maxTemperature()
                + ":b" + bias.hashCode()
                + ":ax" + AxisMapHolder.revision()
                + ":co" + ContinuityHolder.revision()
                + ":np" + NumberProviders.revision();
        List<ElementCount> refined = OVERRIDES.get(key);
        if (refined != null) {
            return Optional.of(refined);
        }
        FormulaBias seedBias = bias;
        return CACHE.computeIfAbsent(key, ignored -> Optional.ofNullable(
                pick(table, familyKey, targets, phase, envelope, key, seedBias)));
    }

    public static void invalidate() {
        CACHE.clear();
    }

    public static void clear() {
        CACHE.clear();
        CANDIDATES.clear();
        SOLVED.clear();
        OVERRIDES.clear();
        DEMAND.clear();
        FORCED.clear();
        PHASE_RELAXED.set(0L);
    }

    public static ContinuityReport refine(ElementTable table) {
        ContinuityRules rules = ContinuityHolder.get();
        PhaseEnvelope envelope = PhaseEnvelopeHolder.get();
        List<Solved> entries = new ArrayList<>(SOLVED.values());
        entries.sort(Comparator.comparing(Solved::key));
        SortedSet<String> axisSet = new TreeSet<>(BindingRulesHolder.get().observables().weights().keySet());
        for (Solved entry : entries) {
            axisSet.addAll(entry.targets().keySet());
        }
        List<String> axes = new ArrayList<>(axisSet);
        Map<String, Double> weights = BindingRulesHolder.get().observables().weights();
        double[] axisWeights = new double[axes.size()];
        for (int a = 0; a < axes.size(); a++) {
            axisWeights[a] = weights.getOrDefault(axes.get(a), 1.0);
        }
        double[][] vectors = new double[entries.size()][axes.size()];
        for (int i = 0; i < entries.size(); i++) {
            for (int a = 0; a < axes.size(); a++) {
                vectors[i][a] = entries.get(i).targets().getOrDefault(axes.get(a), 0.0);
            }
        }
        List<List<Integer>> neighbors = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            neighbors.add(nearest(vectors, axisWeights, i, rules.neighbors(), rules.maxDistance(),
                    classOf(entries.get(i).key()), entries));
        }
        double before = continuity(entries, neighbors, false);
        double random = randomMean(entries);
        Set<String> distinctBefore = new HashSet<>();
        for (Solved entry : entries) {
            distinctBefore.add(formula(table, entry.current()));
        }
        if (rules.lambda() <= 0.0) {
            Set<String> targets = new HashSet<>();
            Map<String, double[]> spread = new TreeMap<>();
            for (Solved entry : entries) {
                targets.add(new TreeMap<>(entry.targets()).toString());
                for (Map.Entry<String, Double> axis : entry.targets().entrySet()) {
                    double[] pair = spread.computeIfAbsent(axis.getKey(),
                            key -> new double[]{axis.getValue(), axis.getValue(), axis.getValue()});
                    pair[0] = Math.min(pair[0], axis.getValue());
                    pair[1] = Math.max(pair[1], axis.getValue());
                }
            }
            StringBuilder text = new StringBuilder();
            for (Map.Entry<String, double[]> entry : spread.entrySet()) {
                double mid = (entry.getValue()[0] + entry.getValue()[1]) / 2.0;
                text.append(entry.getKey()).append('=')
                        .append(Math.round(entry.getValue()[0] * 100) / 100.0).append("..")
                        .append(Math.round(entry.getValue()[1] * 100) / 100.0).append(' ');
            }
            return new ContinuityReport(before, before, random, distinctBefore.size(),
                    distinctBefore.size(), distinctBefore.stream().sorted().limit(12).toList(),
                    targets.size(), text.toString());
        }
        for (int i = 0; i < entries.size(); i++) {
            Solved entry = entries.get(i);
            List<Integer> near = neighbors.get(i);
            List<ElementCount> best = entry.current();
            double bestOwn = Double.MAX_VALUE;
            for (List<ElementCount> candidate : entry.candidates()) {
                if (matchesPhase(table, candidate, entry.phase(), envelope)) {
                    bestOwn = Math.min(bestOwn, score(table, candidate, entry.targets()));
                }
            }
            double cutoff = bestOwn + rules.refineEpsilon();
            double bestCost = Double.MAX_VALUE;
            for (List<ElementCount> candidate : entry.candidates()) {
                if (!matchesPhase(table, candidate, entry.phase(), envelope)) {
                    continue;
                }
                double own = score(table, candidate, entry.targets());
                if (own > cutoff) {
                    continue;
                }
                double cost = own + rules.lambda() * penalty(candidate, near, entries);
                if (cost < bestCost) {
                    bestCost = cost;
                    best = candidate;
                }
            }
            OVERRIDES.put(entry.key(), List.copyOf(best));
        }
        double after = continuity(entries, neighbors, true);
        Set<String> distinctAfter = new HashSet<>();
        for (Solved entry : entries) {
            distinctAfter.add(formula(table, OVERRIDES.getOrDefault(entry.key(), entry.current())));
        }
        Set<String> targetKeys = new HashSet<>();
        for (Solved entry : entries) {
            targetKeys.add(new TreeMap<>(entry.targets()).toString());
        }
        return new ContinuityReport(before, after, random, distinctBefore.size(), distinctAfter.size(),
                distinctAfter.stream().sorted().limit(12).toList(), targetKeys.size(), "");
    }

    private static List<Integer> nearest(double[][] vectors, double[] axisWeights, int index,
                                         int count, double maxDistance, String materialClass,
                                         List<Solved> entries) {
        List<Integer> order = new ArrayList<>();
        double[] distances = new double[vectors.length];
        for (int i = 0; i < vectors.length; i++) {
            if (i == index || !materialClass.equals(classOf(entries.get(i).key()))) {
                continue;
            }
            double distance = profileDistance(vectors[index], vectors[i], axisWeights);
            if (distance <= maxDistance) {
                distances[i] = distance;
                order.add(i);
            }
        }
        order.sort(Comparator.comparingDouble(i -> distances[i]));
        return order.size() <= count ? order : new ArrayList<>(order.subList(0, count));
    }

    private static String classOf(String key) {
        int start = key.indexOf("mat/");
        if (start < 0) {
            return key;
        }
        String body = key.substring(start + 4);
        int first = body.indexOf('_');
        int second = first < 0 ? -1 : body.indexOf('_', first + 1);
        int third = second < 0 ? -1 : body.indexOf('_', second + 1);
        return third < 0 ? body : body.substring(0, third);
    }

    private static double profileDistance(double[] left, double[] right, double[] axisWeights) {
        double weighted = 0.0;
        double total = 0.0;
        for (int i = 0; i < left.length; i++) {
            weighted += axisWeights[i] * Math.abs(left[i] - right[i]);
            total += axisWeights[i];
        }
        return total <= 0.0 ? 0.0 : weighted / total;
    }

    private static double penalty(List<ElementCount> candidate, List<Integer> neighbors,
                                  List<Solved> entries) {
        if (neighbors.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (int neighbor : neighbors) {
            Solved entry = entries.get(neighbor);
            total += compositionDistance(candidate,
                    OVERRIDES.getOrDefault(entry.key(), entry.current()));
        }
        return total / neighbors.size();
    }

    private static double continuity(List<Solved> entries, List<List<Integer>> neighbors, boolean after) {
        double total = 0.0;
        int count = 0;
        for (int i = 0; i < entries.size(); i++) {
            Solved mine = entries.get(i);
            List<ElementCount> left = after
                    ? OVERRIDES.getOrDefault(mine.key(), mine.current()) : mine.current();
            for (int neighbor : neighbors.get(i)) {
                Solved other = entries.get(neighbor);
                List<ElementCount> right = after
                        ? OVERRIDES.getOrDefault(other.key(), other.current()) : other.current();
                total += compositionDistance(left, right);
                count++;
            }
        }
        return count == 0 ? 0.0 : total / count;
    }

    private static double randomMean(List<Solved> entries) {
        double total = 0.0;
        int count = 0;
        for (int i = 0; i < entries.size(); i++) {
            int j = (i * 97 + 13) % entries.size();
            if (j == i) {
                continue;
            }
            total += compositionDistance(entries.get(i).current(), entries.get(j).current());
            count++;
        }
        return count == 0 ? 0.0 : total / count;
    }

    public static double compositionDistance(List<ElementCount> left, List<ElementCount> right) {
        Map<Integer, Integer> counts = new HashMap<>();
        int atomsLeft = 0;
        int atomsRight = 0;
        for (ElementCount entry : left) {
            counts.merge(entry.elementIndex(), entry.count(), Integer::sum);
            atomsLeft += entry.count();
        }
        for (ElementCount entry : right) {
            counts.merge(entry.elementIndex(), -entry.count(), Integer::sum);
            atomsRight += entry.count();
        }
        int diff = 0;
        for (int value : counts.values()) {
            diff += Math.abs(value);
        }
        int scale = 2 * Math.max(1, Math.max(atomsLeft, atomsRight));
        return (double) diff / scale;
    }

    public static long phaseRelaxed() {
        return PHASE_RELAXED.get();
    }

    public static String latticeStats(ElementTable table) {
        List<List<ElementCount>> candidates = candidates(table);
        int valid = 0;
        Set<String> means = new HashSet<>();
        for (List<ElementCount> candidate : candidates) {
            if (!CompoundGenerator.validComposition(table, candidate)) {
                continue;
            }
            valid++;
            StringBuilder key = new StringBuilder();
            for (String axis : List.of("cohesion", "reactivity", "energy", "affinity", "valence")) {
                key.append(Math.round(mean(table, candidate, axis) * 1000.0)).append(',');
            }
            means.add(key.toString());
        }
        return "candidates=" + candidates.size() + ", valid=" + valid + ", meanVectors=" + means.size();
    }

    public static void record(String key, List<ElementCount> composition) {
        SOLVED.putIfAbsent(key, new Solved(key, Map.of(), null, List.of(composition), List.copyOf(composition)));
    }

    public static Set<List<ElementCount>> solvedCompositions() {
        Set<List<ElementCount>> result = new HashSet<>();
        for (Solved entry : SOLVED.values()) {
            result.add(OVERRIDES.getOrDefault(entry.key(), entry.current()));
        }
        result.addAll(DEMAND);
        return result;
    }

    public static Optional<List<ElementCount>> demand(ElementTable table, String id,
                                                      Map<String, Double> min, Map<String, Double> max) {
        PhaseEnvelope envelope = PhaseEnvelopeHolder.get();
        for (List<ElementCount> candidate : candidates(table)) {
            if (!CompoundGenerator.validComposition(table, candidate)) {
                continue;
            }
            if (!matchesPhase(table, candidate, Phase.SOLID, envelope)) {
                continue;
            }
            boolean accepted = true;
            for (Map.Entry<String, Double> bound : min.entrySet()) {
                if (mean(table, candidate, bound.getKey()) < bound.getValue()) {
                    accepted = false;
                    break;
                }
            }
            if (accepted) {
                for (Map.Entry<String, Double> bound : max.entrySet()) {
                    if (mean(table, candidate, bound.getKey()) > bound.getValue()) {
                        accepted = false;
                        break;
                    }
                }
            }
            if (accepted) {
                DEMAND.add(List.copyOf(candidate));
                return Optional.of(List.copyOf(candidate));
            }
        }
        return Optional.empty();
    }

    public static void force(ResourceLocation item, List<ElementCount> composition) {
        FORCED.put(item, List.copyOf(composition));
    }

    public static List<ElementCount> forced(ResourceLocation item) {
        return FORCED.get(item);
    }

    public static double meltingPoint(ElementTable table, List<ElementCount> composition) {
        CompoundMetrics metrics = CompoundMetrics.of(table, composition);
        return PhaseResolver.meltingPoint(metrics.cohesion(), metrics.valence(), metrics.polarity(),
                ThermoHolder.get());
    }

    public static double boilingPoint(ElementTable table, List<ElementCount> composition) {
        CompoundMetrics metrics = CompoundMetrics.of(table, composition);
        return PhaseResolver.boilingPoint(metrics.cohesion(), metrics.valence(), metrics.mass(),
                ThermoHolder.get());
    }

    public static Phase phaseOf(ElementTable table, List<ElementCount> composition) {
        return phaseAt(table, composition, ThermoHolder.get().standardTemperature());
    }

    public static Phase phaseAt(ElementTable table, List<ElementCount> composition, double temperature) {
        if (table == null || composition == null) {
            return null;
        }
        ThermoRules rules = ThermoHolder.get();
        CompoundMetrics metrics = CompoundMetrics.of(table, composition);
        return PhaseResolver.resolve(metrics.cohesion(), metrics.polarity(), metrics.valence(),
                metrics.mass(), metrics.energy(),
                temperature, rules.standardPressure(), rules);
    }

    private static boolean matchesPhase(ElementTable table, List<ElementCount> composition,
                                        Phase phase, PhaseEnvelope envelope) {
        if (phase == null) {
            return true;
        }
        return phaseAt(table, composition, envelope.minTemperature()) == phase
                && phaseAt(table, composition, envelope.maxTemperature()) == phase;
    }

    public static Phase phaseOf(ElementTable table, String familyKey, Map<String, Double> targets) {
        return solve(table, familyKey, targets).map(value -> phaseOf(table, value)).orElse(null);
    }

    public static String formula(ElementTable table, List<ElementCount> composition) {
        if (composition == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (ElementCount entry : composition) {
            builder.append(table.at(entry.elementIndex()).symbol());
            if (entry.variantId() > 0) {
                var variant = table.variantView(entry.elementIndex(), entry.variantId());
                builder.append('-').append(variant == null
                        ? entry.variantId() : variant.coreCount());
            }
            if (entry.count() > 1) {
                builder.append(entry.count());
            }
        }
        return builder.toString();
    }

    public static double molarMass(ElementTable table, List<ElementCount> composition) {
        if (composition == null) {
            return 0.0;
        }
        double total = 0.0;
        for (ElementCount entry : composition) {
            total += entry.count() * ElementMass.mass(
                    table, entry.elementIndex(), entry.variantId());
        }
        return total;
    }

    public static double mean(ElementTable table, List<ElementCount> composition, String axis) {
        if (composition == null) {
            return 0.0;
        }
        double total = 0.0;
        double atoms = 0.0;
        for (ElementCount entry : composition) {
            Element element = table.at(entry.elementIndex());
            total += value(element, axis) * entry.count();
            atoms += entry.count();
        }
        return atoms == 0.0 ? 0.0 : total / atoms;
    }

    private static double value(Element element, String axis) {
        return switch (axis.toLowerCase(Locale.ROOT)) {
            case "cohesion" -> element.cohesion();
            case "reactivity" -> element.reactivity();
            case "energy" -> element.energy();
            case "affinity" -> element.affinity();
            case "valence" -> element.valence();
            default -> 0.0;
        };
    }

    public static List<List<ElementCount>> rankedSolid(ElementTable table, Map<String, Double> targets,
            java.util.function.Predicate<List<ElementCount>> allowed, int limit) {
        return rankedPhase(table, targets, Phase.SOLID, allowed, limit);
    }

    public static List<List<ElementCount>> rankedPhase(ElementTable table, Map<String, Double> targets, Phase phase,
            java.util.function.Predicate<List<ElementCount>> allowed, int limit) {
        record Ranked(List<ElementCount> counts, double loss) {}
        var ranked = new ArrayList<Ranked>();
        if (table == null || targets.isEmpty() || limit <= 0) {
            return List.of();
        }
        for (var candidate : candidates(table)) {
            if (allowed.test(candidate) && CompoundGenerator.validComposition(table, candidate)) {
                ranked.add(new Ranked(candidate, score(table, candidate, targets)));
            }
        }
        ranked.sort(Comparator.comparingDouble(Ranked::loss).thenComparing(value -> new SpeciesIdentity(value.counts(), Optional.empty()).key()));
        var results = new ArrayList<List<ElementCount>>();
        for (var candidate : ranked) {
            if (phaseOf(table, candidate.counts()) == phase) {
                results.add(candidate.counts());
                if (results.size() >= limit) {
                    break;
                }
            }
        }
        return List.copyOf(results);
    }

    private static List<ElementCount> pick(ElementTable table, String familyKey,
                                           Map<String, Double> targets, Phase phase,
                                           PhaseEnvelope envelope, String key,
                                           FormulaBias bias) {
        List<List<ElementCount>> candidates = candidates(table);
        int[] top = new int[PHASE_CANDIDATES];
        double[] scores = new double[PHASE_CANDIDATES];
        Arrays.fill(top, -1);
        int bestAny = -1;
        double bestAnyScore = Double.MAX_VALUE;
        for (int i = 0; i < candidates.size(); i++) {
            List<ElementCount> candidate = candidates.get(i);
            if (!CompoundGenerator.validComposition(table, candidate)) {
                continue;
            }
            double score = score(table, candidate, targets, bias);
            if (score < bestAnyScore) {
                bestAnyScore = score;
                bestAny = i;
            }
            insertTop(top, scores, i, score);
        }
        if (bestAny < 0) {
            return null;
        }
        double cutoff = scores[0] + ContinuityHolder.get().tieEpsilon();
        List<Integer> eligible = new ArrayList<>();
        for (int slot = 0; slot < top.length && top[slot] >= 0; slot++) {
            if (scores[slot] > cutoff) {
                break;
            }
            if (phase == null || matchesPhase(table, candidates.get(top[slot]), phase, envelope)) {
                eligible.add(top[slot]);
            }
        }
        int chosenIndex;
        if (eligible.isEmpty()) {
            if (phase != null) {
                PHASE_RELAXED.incrementAndGet();
            }
            chosenIndex = bestAny;
        } else {
            chosenIndex = eligible.getFirst();
        }
        List<ElementCount> chosen = candidates.get(chosenIndex);
        List<List<ElementCount>> shortlist = new ArrayList<>();
        for (int slot = 0; slot < top.length && top[slot] >= 0; slot++) {
            shortlist.add(candidates.get(top[slot]));
        }
        if (!shortlist.contains(chosen)) {
            shortlist.addFirst(chosen);
        }
        List<ElementCount> result = List.copyOf(chosen);
        SOLVED.put(key, new Solved(key, targets, phase, List.copyOf(shortlist), result));
        return result;
    }

    private static void insertTop(int[] top, double[] scores, int index, double score) {
        int limit = top.length - 1;
        if (top[limit] >= 0 && score >= scores[limit]) {
            return;
        }
        int slot = limit;
        while (slot > 0 && (top[slot - 1] < 0 || score < scores[slot - 1])) {
            top[slot] = top[slot - 1];
            scores[slot] = scores[slot - 1];
            slot--;
        }
        top[slot] = index;
        scores[slot] = score;
    }

    private static double score(ElementTable table, List<ElementCount> composition,
                                Map<String, Double> targets) {
        return score(table, composition, targets, FormulaBias.NONE);
    }

    private static double score(ElementTable table, List<ElementCount> composition,
                                Map<String, Double> targets, FormulaBias bias) {
        int atoms = 0;
        for (ElementCount entry : composition) {
            atoms += entry.count();
        }
        double total = AxisMapHolder.get().mdlPerAtom() * (atoms - 1);
        if (targets.isEmpty()) {
            return total;
        }
        SortedSet<String> axes = new TreeSet<>(targets.keySet());
        for (String axis : axes) {
            double diff = mean(table, composition, axis) - targets.get(axis);
            total += diff * diff;
        }
        if (bias != null && bias.active()) {
            int kinds = composition.size();
            if (bias.elementsMax() > 0 && kinds > bias.elementsMax()) {
                total += 1000.0 * (kinds - bias.elementsMax());
            }
            total -= bias.hetero() * kinds;
            if (bias.chain() != 0.0) {
                total -= bias.chain() * (10.0 - mean(table, composition, "cohesion")) / 10.0;
            }
            if (bias.ring() != 0.0) {
                total -= bias.ring() * (mean(table, composition, "cohesion")
                        + mean(table, composition, "valence")) / 20.0;
            }
        }
        return total;
    }

    private static List<List<ElementCount>> candidates(ElementTable table) {
        return CANDIDATES.computeIfAbsent(table.seed(), seed -> buildCandidates(table));
    }

    private static List<List<ElementCount>> buildCandidates(ElementTable table) {
        int count = table.elements().size();
        List<List<ElementCount>> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            for (int atoms = 1; atoms <= MAX_ATOMS; atoms++) {
                result.add(List.of(new ElementCount(i, atoms)));
            }
        }
        for (int i = 0; i < count; i++) {
            for (int j = i + 1; j < count; j++) {
                for (int a = 1; a <= 3; a++) {
                    for (int b = 1; b <= 3; b++) {
                        result.add(List.of(new ElementCount(i, a), new ElementCount(j, b)));
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    public record ContinuityReport(double knnBefore, double knnAfter, double randomMean,
                                   int distinctBefore, int distinctAfter, List<String> formulas,
                                   int distinctTargets, String targetSpread) {
        public double ratioBefore() {
            return randomMean <= 0.0 ? 1.0 : knnBefore / randomMean;
        }

        public double ratioAfter() {
            return randomMean <= 0.0 ? 1.0 : knnAfter / randomMean;
        }
    }

    private record Solved(String key, Map<String, Double> targets, Phase phase,
                          List<List<ElementCount>> candidates, List<ElementCount> chosen) {
        List<ElementCount> current() {
            return chosen;
        }
    }
}
