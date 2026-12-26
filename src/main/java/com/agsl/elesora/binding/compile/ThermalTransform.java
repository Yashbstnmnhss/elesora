package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.ReactionSpec;
import com.agsl.elesora.binding.ReactionHolder;
import com.agsl.elesora.binding.ReactionDelta;
import com.agsl.elesora.binding.SubstanceGroups;
import com.agsl.elesora.binding.SourceBlocks;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.thermo.Phase;
import java.util.ArrayList;
import java.util.TreeSet;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

public final class ThermalTransform {
    private static final Set<String> TYPES = Set.of("minecraft:smelting", "minecraft:blasting",
            "minecraft:smoking", "minecraft:campfire_cooking");

    private ThermalTransform() {}

    private record WetPlan(Set<ResourceLocation> members, ResourceLocation product,
                           List<ElementCount> wet, List<ElementCount> dry) {}
    private static volatile List<WetPlan> wetPlans = List.of();

    public static Optional<List<ElementCount>> consensus(List<RecipeGraph.Edge> edges,
            Function<ResourceLocation, Optional<List<ElementCount>>> transform) {
        List<ElementCount> consensus = null;
        for (var edge : edges) {
            if (edge.selfReferential() || edge.secondary()) {
                continue;
            }
            if (!TYPES.contains(edge.type()) || edge.count() != 1 || edge.slots().size() != 1
                    || edge.slots().getFirst().candidates().isEmpty()) {
                return Optional.empty();
            }
            for (var id : edge.slots().getFirst().candidates()) {
                var candidate = transform.apply(id);
                if (candidate.isEmpty() || candidate.get().isEmpty()) {
                    return Optional.empty();
                }
                if (consensus != null && !consensus.equals(candidate.get())) {
                    return Optional.empty();
                }
                consensus = List.copyOf(candidate.get());
            }
        }
        return Optional.ofNullable(consensus);
    }

    public static Optional<List<ElementCount>> derive(ElementTable table, ResourceLocation id,
            Function<ResourceLocation, List<ElementCount>> source) {
        var reaction = ReactionHolder.byProduct(id);
        if (reaction != null && reaction.releaseContent() != null) {
            return consensus(RecipeGraph.edgesOf(id), input -> {
                if (!input.equals(reaction.base())) {
                    return Optional.empty();
                }
                var retained = ReactionDelta.apply(table, source.apply(input), reaction);
                return retained.isEmpty() ? Optional.empty() : Optional.of(retained);
            });
        }
        return consensus(RecipeGraph.edgesOf(id), input -> FoodSystem.cookedComposition(table, input, source.apply(input)));
    }

    public static List<String> prepareWetSources(ElementTable table) {
        var unresolved = new ArrayList<String>();
        var plans = new ArrayList<WetPlan>();
        for (var reaction : ReactionHolder.reactions()) {
            if (reaction.releaseContent() == null) {
                continue;
            }
            var edges = RecipeGraph.edgesOf(reaction.product());
            var wetBase = reaction.base();
            var direct = consensus(edges, input -> input.equals(wetBase)
                    ? Optional.of(CompositionStore.get(wetBase)) : Optional.empty());
            var released = ContainerContentSpec.declaredComposition(table, reaction.releaseContent());
            if (direct.isEmpty() || direct.get().isEmpty() || released.isEmpty() || released.get().isEmpty()) {
                unresolved.add(reaction.id() + ": missing thermal source or volatile content");
                continue;
            }
            var dry = direct.get();
            var water = ContainerContentSpec.scale(released.get(), reaction.releaseUnits());
            var wet = ContainerContentSpec.combine(dry, water);
            if (CompositionSolver.phaseOf(table, dry) != Phase.SOLID || CompositionSolver.phaseOf(table, wet) != Phase.SOLID) {
                var profile = BindingSolver.targetsOf(wetBase);
                if (profile.isEmpty()) {
                    var observed = new java.util.TreeMap<String, Double>();
                    for (var axis : List.of("cohesion", "reactivity", "affinity", "energy", "valence")) {
                        observed.put(axis, CompositionSolver.mean(table, dry, axis));
                    }
                    profile = observed;
                }
                var alternatives = CompositionSolver.rankedSolid(table, profile,
                        counts -> CompositionSolver.phaseOf(table, ContainerContentSpec.combine(counts, water)) == Phase.SOLID, 1);
                if (alternatives.isEmpty()) {
                    unresolved.add(reaction.id() + ": no supported solid wet matrix");
                    continue;
                }
                dry = alternatives.getFirst();
                wet = ContainerContentSpec.combine(dry, water);
            }
            var members = new TreeSet<ResourceLocation>();
            members.add(wetBase);
            members.addAll(SubstanceGroups.physicalMembersOf(wetBase));
            RecipeGraph.reversiblePacking().forEach((packed, unpacked) -> {
                if (unpacked.equals(wetBase)) {
                    members.add(packed);
                }
            });
            var sourceBlock = SourceBlocks.blockOf(wetBase);
            if (sourceBlock != null && packingUnits(wetBase, sourceBlock) > 1) {
                members.add(sourceBlock);
            }
            for (var item : RecipeGraph.edges().keySet()) {
                if (packingUnits(wetBase, item) > 1) {
                    members.add(item);
                }
            }
            plans.add(new WetPlan(Set.copyOf(members), reaction.product(), List.copyOf(wet), List.copyOf(dry)));
        }
        wetPlans = List.copyOf(plans);
        applyWetSources();
        return List.copyOf(unresolved);
    }

    static int packingUnits(ResourceLocation base, ResourceLocation packed) {
        if (base.equals(packed)) {
            return 1;
        }
        var units = new TreeSet<Integer>();
        for (var edge : RecipeGraph.edgesOf(packed)) {
            if (edge.selfReferential() || !"minecraft:crafting".equals(edge.type()) || edge.count() != 1
                    || edge.slots().size() < 2 || !edge.slots().stream().allMatch(slot -> slot.candidates().equals(List.of(base)))) {
                return 0;
            }
            units.add(edge.slots().size());
        }
        return units.size() == 1 ? units.first() : 0;
    }

    public record WetAssembly(ResourceLocation dryProduct, ResourceLocation volatileContent,
                              List<ElementCount> release, int releaseUnits, int packingUnits) {}

    public static WetAssembly wetAssembly(ElementTable table, ResourceLocation member,
                                          Function<ResourceLocation, List<ElementCount>> source) {
        for (var reaction : ReactionHolder.reactions()) {
            if (reaction.releaseContent() == null) {
                continue;
            }
            int units = packingUnits(reaction.base(), member);
            if (units <= 0) {
                continue;
            }
            var dry = source.apply(reaction.product());
            var wet = source.apply(member);
            var released = ContainerContentSpec.declaredComposition(table, reaction.releaseContent());
            if (dry != null && !dry.isEmpty() && wet != null && !wet.isEmpty() && released.isPresent()
                    && ContainerContentSpec.combine(dry, ContainerContentSpec.scale(released.get(), reaction.releaseUnits())).equals(wet)) {
                return new WetAssembly(reaction.product(), reaction.releaseContent(), released.get(), reaction.releaseUnits(), units);
            }
        }
        return null;
    }

    public static int applyWetSources() {
        int changed = 0;
        for (var plan : wetPlans) {
            for (var member : new TreeSet<>(plan.members())) {
                if (!CompositionStore.get(member).equals(plan.wet())) {
                    changed++;
                }
                CompositionSolver.force(member, plan.wet());
                CompositionStore.put(member, plan.wet());
                PartLedger.remove(member);
            }
            if (!CompositionStore.get(plan.product()).equals(plan.dry())) {
                changed++;
            }
            CompositionSolver.force(plan.product(), plan.dry());
            CompositionStore.put(plan.product(), plan.dry());
            PartLedger.remove(plan.product());
        }
        return changed;
    }

    static Double massBound(ElementTable table, ResourceLocation id, ToDoubleFunction<ResourceLocation> mass) {
        var product = CompositionStore.get(id);
        var transformed = derive(table, id, CompositionStore::get);
        if (table == null || transformed.isEmpty() || !transformed.get().equals(product)) {
            return null;
        }
        double productMolarMass = CompositionSolver.molarMass(table, product);
        double bound = Double.POSITIVE_INFINITY;
        for (var edge : RecipeGraph.edgesOf(id)) {
            if (edge.selfReferential() || edge.secondary()) {
                continue;
            }
            for (var source : edge.slots().getFirst().candidates()) {
                double input = mass.applyAsDouble(source);
                double sourceMolarMass = CompositionSolver.molarMass(table, CompositionStore.get(source));
                double ratio = productMolarMass / sourceMolarMass;
                if (!Double.isFinite(input) || input <= 0.0 || !Double.isFinite(ratio) || ratio <= 0.0 || ratio >= 1.0) {
                    return null;
                }
                bound = Math.min(bound, input * ratio);
            }
        }
        return Double.isFinite(bound) && bound > 0.0 ? bound : null;
    }

    public static int freeze(ElementTable table) {
        int updated = 0;
        for (var id : RecipeGraph.edges().keySet().stream().sorted().toList()) {
            if (BindingSolver.ignored(id)) {
                continue;
            }
            var result = derive(table, id, CompositionStore::get);
            if (result.isPresent() && !result.get().equals(CompositionStore.get(id))) {
                CompositionSolver.force(id, result.get());
                CompositionStore.put(id, result.get());
                PartLedger.remove(id);
                updated++;
            }
        }
        return updated;
    }
}
