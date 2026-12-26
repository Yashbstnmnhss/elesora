package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.BundleHolder;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.NicheHolder;
import com.agsl.elesora.binding.NicheSpec;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.SubstanceGroups;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.OreView;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import java.util.*;
import java.util.function.Predicate;

public final class MineralLineage {
    private static final Set<String> THERMAL = Set.of("minecraft:smelting", "minecraft:blasting");
    private static final TagKey<Item> RAW = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:raw_materials"));
    private static final List<String> AXES = List.of("cohesion", "reactivity", "affinity", "energy", "valence");

    private MineralLineage() {}

    public record Report(int refined, int raw, int ores, List<String> unresolved) {}

    public static Report prepare(ElementTable table, Map<ResourceLocation, OreView.OreSpec> ores) {
        var families = new TreeMap<ResourceLocation, List<OreView.OreSpec>>();
        ores.values().forEach(ore -> families.computeIfAbsent(ore.mineral(), key -> new ArrayList<>()).add(ore));
        var bundles = new TreeMap<>(BundleHolder.all());
        var unresolved = new ArrayList<String>();
        int refined = 0, raw = 0, oreCount = 0;
        var assigned = new HashMap<List<ElementCount>, Map<String, Double>>();
        var fuel = AbstractFurnaceBlockEntity.getFuel();
        var pigmentSources = PigmentCompile.sources();
        var pigmentMatrix = PigmentCompile.matrix(table);
        for (var family : families.entrySet()) {
            var product = family.getKey();
            var oreIds = new TreeSet<ResourceLocation>();
            family.getValue().forEach(spec -> oreIds.add(spec.ore()));
            var candidates = thermalInputs(RecipeGraph.edgesOf(product));
            if (candidates.isEmpty() || candidates.stream().anyMatch(id -> !oreIds.contains(id) && !isRaw(id))) {
                unresolved.add(product + ": incompatible thermal inputs");
                continue;
            }
            var rawIds = candidates.stream().filter(MineralLineage::isRaw).sorted().toList();
            var desired = CompositionStore.get(product);
            var rawCounts = new ArrayList<>(rawIds.stream().map(CompositionStore::get).toList());
            if (desired.isEmpty() || rawCounts.stream().anyMatch(List::isEmpty)) {
                unresolved.add(product + ": missing source composition");
                continue;
            }
            var productTargets = BindingSolver.targetsOf(product);
            if (productTargets.isEmpty()) {
                productTargets = observedProfile(table, desired);
            }
            var constraints = rawIds.size() == 1 ? BindingSolver.declaredProfile(rawIds.getFirst()) : Map.<String, Double>of();
            var observed = observedNiches(product, fuel);
            var distinction = new TreeMap<>(constraints.isEmpty() ? productTargets : constraints);
            observed.forEach(niche -> distinction.put("niche:" + niche.id(), 1.0));
            Predicate<List<ElementCount>> functional = value -> acceptsNiches(table, value, observed)
                    && (!pigmentSources.contains(product) || pigmentMatrix.isEmpty() || contains(value, pigmentMatrix));
            Predicate<List<ElementCount>> solid = value -> CompoundGenerator.validComposition(table, value)
                    && CompositionSolver.phaseOf(table, value) == Phase.SOLID && value.size() <= 2 && functional.test(value);
            Predicate<List<ElementCount>> distinct = value -> !assigned.containsKey(ratio(value)) || assigned.get(ratio(value)).equals(distinction);
            List<ElementCount> retained;
            if (rawIds.isEmpty()) {
                var ranked = CompositionSolver.rankedSolid(table, productTargets, value -> value.size() <= 2 && distinct.test(value) && functional.test(value), 1);
                retained = ranked.isEmpty() ? List.of() : ranked.getFirst();
            } else if (!constraints.isEmpty()) {
                retained = List.of();
                var possibleRaw = CompositionSolver.rankedSolid(table, constraints, value -> value.size() <= 2, 128);
                var target = desired;
                for (var candidate : possibleRaw) {
                    var candidateRetained = retained(candidate, target, value -> solid.test(value) && distinct.test(value) && !ratio(value).equals(ratio(candidate)),
                            value -> distance(table, target, value));
                    if (!candidateRetained.isEmpty()) {
                        rawCounts.set(0, candidate);
                        retained = candidateRetained;
                        break;
                    }
                }
                if (retained.isEmpty()) {
                    for (var candidate : possibleRaw) {
                        var candidateRetained = retained(candidate, target, value -> solid.test(value) && distinct.test(value),
                                value -> distance(table, target, value));
                        if (!candidateRetained.isEmpty()) {
                            rawCounts.set(0, candidate);
                            retained = candidateRetained;
                            unresolved.add(product + ": no proven chemically distinct loss; requires residual allocation");
                            break;
                        }
                    }
                }
            } else {
                retained = retained(commonCounts(rawCounts), desired, value -> solid.test(value) && distinct.test(value),
                        value -> distance(table, desired, value));
            }
            if (retained.isEmpty()) {
                unresolved.add(product + ": no solid refinement satisfying source and distinct observations");
                continue;
            }
            var rawById = new TreeMap<ResourceLocation, List<ElementCount>>();
            for (int i = 0; i < rawIds.size(); i++) {
                rawById.put(rawIds.get(i), rawCounts.get(i));
            }
            var staged = new TreeMap<ResourceLocation, List<ElementCount>>();
            var stagedBundles = new TreeMap<ResourceLocation, Bundle>();
            boolean complete = true;
            for (var ore : family.getValue().stream().sorted(Comparator.comparing(OreView.OreSpec::ore)).toList()) {
                var old = bundles.get(ore.ore());
                var refinedKey = SubstanceGroups.canonical(product).toString();
                if (old == null || old.single() || !old.fractions().containsKey(refinedKey)) {
                    complete = false;
                    break;
                }
                var deposit = product;
                var drop = ore.drop();
                if (drop != null && rawIds.contains(drop)) {
                    deposit = drop;
                } else if (drop == null || !drop.equals(ore.ore()) && !SubstanceGroups.canonical(drop).equals(SubstanceGroups.canonical(product))) {
                    complete = false;
                    break;
                }
                var depositCounts = deposit.equals(product) ? retained : rawById.getOrDefault(deposit, List.of());
                var counts = new ArrayList<>(depositCounts);
                if (counts.isEmpty()) {
                    complete = false;
                    break;
                }
                var weights = new TreeMap<String, Double>(old.fractions());
                double grade = weights.remove(refinedKey);
                var components = new TreeMap<String, List<ElementCount>>();
                for (String gangue : weights.keySet()) {
                    var component = BindingSolver.componentCounts(table, gangue);
                    if (component.isEmpty()) {
                        complete = false;
                        break;
                    }
                    components.put(gangue, component);
                }
                if (!complete) {
                    break;
                }
                String depositKey = SubstanceGroups.canonical(deposit).toString();
                weights.merge(depositKey, grade, Double::sum);
                components.put(depositKey, depositCounts);
                var mixture = oreMixture(weights, components, depositKey);
                if (!contains(mixture, retained)) {
                    complete = false;
                    break;
                }
                staged.put(ore.ore(), mixture);
                stagedBundles.put(ore.ore(), Bundle.normalize(weights));
            }
            if (!complete) {
                unresolved.add(product + ": unresolved ore deposit or gangue evidence");
                continue;
            }
            forceGroup(product, retained);
            for (int i = 0; i < rawIds.size(); i++) {
                forceGroup(rawIds.get(i), rawCounts.get(i));
            }
            staged.forEach(MineralLineage::forceGroup);
            bundles.putAll(stagedBundles);
            assigned.putIfAbsent(ratio(retained), distinction);
            refined++;
            raw += rawIds.size();
            oreCount += staged.size();
        }
        BundleHolder.set(bundles);
        return new Report(refined, raw, oreCount, List.copyOf(unresolved));
    }

    static List<NicheSpec> observedNiches(ResourceLocation id, Map<Item, Integer> fuel) {
        var item = BuiltInRegistries.ITEM.get(id);
        var capabilities = new HashSet<String>();
        if (fuel.getOrDefault(item, 0) > 0) {
            capabilities.add("fuel");
        }
        if (Arrays.stream(Tiers.values()).anyMatch(tier -> tier.getRepairIngredient().test(item.getDefaultInstance()))) {
            capabilities.add("equipment_tier");
        }
        return NicheHolder.get().stream().filter(niche -> capabilities.contains(niche.observedCapability()))
                .sorted(Comparator.comparing(NicheSpec::id)).toList();
    }

    static boolean acceptsNiches(ElementTable table, List<ElementCount> counts, List<NicheSpec> niches) {
        return !counts.isEmpty() && niches.stream().allMatch(niche -> niche.accepts(observedProfile(table, counts)));
    }

    static boolean refiningEdge(RecipeGraph.Edge edge) {
        var ores = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:ores"));
        return THERMAL.contains(edge.type()) && edge.slots().size() == 1 && edge.slots().getFirst().candidates().stream()
                .anyMatch(id -> isRaw(id) || BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().is(ores));
    }

    private static boolean isRaw(ResourceLocation id) {
        return BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().is(RAW);
    }

    static Set<ResourceLocation> thermalInputs(List<RecipeGraph.Edge> edges) {
        var result = new TreeSet<ResourceLocation>();
        for (var edge : edges) {
            if (!THERMAL.contains(edge.type()) || edge.selfReferential()) {
                continue;
            }
            if (edge.count() != 1 || edge.slots().size() != 1 || edge.slots().getFirst().candidates().isEmpty()) {
                return Set.of();
            }
            result.addAll(edge.slots().getFirst().candidates());
        }
        return Collections.unmodifiableSet(result);
    }

    public static List<ElementCount> commonCounts(List<List<ElementCount>> sources) {
        var common = new TreeMap<ElementVariantKey, Integer>();
        boolean first = true;
        for (var source : sources) {
            var current = new TreeMap<ElementVariantKey, Integer>();
            source.forEach(count -> current.merge(ElementVariantKey.of(count), count.count(), Math::addExact));
            if (first) {
                common.putAll(current);
                first = false;
            } else {
                common.replaceAll((key, count) -> Math.min(count, current.getOrDefault(key, 0)));
                common.values().removeIf(count -> count <= 0);
            }
        }
        return common.entrySet().stream().map(entry -> entry.getKey().withCount(entry.getValue())).toList();
    }

    public static boolean contains(List<ElementCount> source, List<ElementCount> product) {
        return !product.isEmpty() && commonCounts(List.of(source, product)).equals(new SpeciesIdentity(product, Optional.empty()).counts());
    }

    static List<ElementCount> retained(List<ElementCount> common, List<ElementCount> desired,
            Predicate<List<ElementCount>> valid, java.util.function.ToDoubleFunction<List<ElementCount>> score) {
        if (common.isEmpty() || common.size() > 12) {
            return List.of();
        }
        var target = new SpeciesIdentity(desired, Optional.empty()).counts();
        if (contains(common, target) && valid.test(target)) {
            return target;
        }
        List<ElementCount> best = List.of();
        double bestScore = Double.POSITIVE_INFINITY;
        for (int mask = 1; mask < (1 << common.size()); mask++) {
            var candidate = new ArrayList<ElementCount>();
            for (int i = 0; i < common.size(); i++) {
                if ((mask & (1 << i)) != 0) {
                    candidate.add(common.get(i));
                }
            }
            if (!valid.test(candidate)) {
                continue;
            }
            double currentScore = score.applyAsDouble(candidate);
            if (Double.isFinite(currentScore) && currentScore < bestScore) {
                best = List.copyOf(candidate);
                bestScore = currentScore;
            }
        }
        return best;
    }

    static List<ElementCount> ratio(List<ElementCount> counts) {
        var values = new TreeMap<ElementVariantKey, Integer>();
        counts.forEach(count -> values.merge(ElementVariantKey.of(count), count.count(), Math::addExact));
        return Conservation.reduceVariants(values);
    }

    static List<ElementCount> oreMixture(Map<String, Double> weights, Map<String, List<ElementCount>> components, String deposit) {
        var ore = components.get(deposit);
        double grade = weights.getOrDefault(deposit, 0.0);
        if (ore == null || ore.isEmpty() || !Double.isFinite(grade) || grade <= 0.0 || !weights.keySet().equals(components.keySet())) {
            return List.of();
        }
        int budget = Math.max(10, (int) Math.ceil(ore.stream().mapToInt(ElementCount::count).sum() / grade));
        if (budget > 4096) {
            return List.of();
        }
        var amounts = new TreeMap<ElementVariantKey, Integer>();
        for (var entry : components.entrySet()) {
            double weight = weights.get(entry.getKey());
            int atoms = entry.getValue().stream().mapToInt(ElementCount::count).sum();
            if (!Double.isFinite(weight) || weight <= 0 || atoms <= 0) {
                return List.of();
            }
            for (var count : entry.getValue()) {
                int amount = Math.max(1, (int) Math.round(budget * weight * count.count() / atoms));
                if (entry.getKey().equals(deposit)) {
                    amount = Math.max(amount, count.count());
                }
                amounts.merge(ElementVariantKey.of(count), amount, Math::addExact);
            }
        }
        return amounts.entrySet().stream().map(entry -> entry.getKey().withCount(entry.getValue())).toList();
    }

    private static Map<String, Double> observedProfile(ElementTable table, List<ElementCount> value) {
        var targets = new TreeMap<String, Double>();
        for (var axis : AXES) {
            targets.put(axis, CompositionSolver.mean(table, value, axis));
        }
        return Map.copyOf(targets);
    }

    private static double distance(ElementTable table, List<ElementCount> target, List<ElementCount> value) {
        double sum = 0.0;
        for (var axis : AXES) {
            double wanted = CompositionSolver.mean(table, target, axis);
            double actual = CompositionSolver.mean(table, value, axis);
            double difference = (wanted - actual) / Math.max(1.0, Math.abs(wanted));
            sum += difference * difference;
        }
        return sum;
    }

    private static void forceGroup(ResourceLocation id, List<ElementCount> composition) {
        CompositionSolver.force(id, composition);
        CompositionStore.put(id, composition);
        for (var member : SubstanceGroups.physicalMembersOf(id)) {
            CompositionSolver.force(member, composition);
            CompositionStore.put(member, composition);
        }
    }
}
