package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.AlloyHolder;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.SubstanceGroups;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.trait.TraitPropagation;
import com.agsl.elesora.binding.trait.TraitRules;
import com.agsl.elesora.binding.trait.TraitMath;
import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.trait.TraitSet;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class TraitCompile {
    private TraitCompile() {
    }

    public static int propagate() {
        if (!BindingCompile.active()) {
            throw new IllegalStateException("Outside binding compilation");
        }
        var rules = TraitRules.all();
        if (rules.isEmpty()) {
            return 0;
        }
        Map<ResourceLocation, Set<ResourceLocation>> blocked = new TreeMap<>();
        for (var id : CompositionStore.allIdentities().keySet()) {
            var issues = TraitRules.resolve(id).issues();
            if (!issues.isEmpty()) {
                blocked.put(id, issues.keySet());
            }
        }
        int total = 0;
        int changed;
        do {
            changed = 0;
            var snapshot = CompositionStore.allIdentities();
            var inputs = new TreeMap<ResourceLocation, TraitSet>();
            snapshot.forEach((id, identity) -> inputs.put(id, identity.traits()));
            for (var entry : snapshot.entrySet()) {
                var id = entry.getKey();
                var identity = entry.getValue();
                var result = evaluate(id, inputs, rules);
                var values = new TreeMap<>(identity.traits().values());
                var conflicts = blocked.getOrDefault(id, Set.of());
                result.traits().values().forEach((key, value) -> {
                    if (!conflicts.contains(key)) {
                        values.putIfAbsent(key, value);
                    }
                });
                var next = new TraitSet(values);
                if (!identity.traits().equals(next)) {
                    CompositionStore.putIdentity(id, new BindingIdentity(identity.species(), next));
                    changed++;
                }
            }
            total += changed;
        } while (changed > 0);
        return total;
    }

    public static TraitMath.Result evaluate(ResourceLocation id, Map<ResourceLocation, TraitSet> inputs,
                                            Map<ResourceLocation, TraitRuleSpec> rules) {
        var sources = new ArrayList<TraitPropagation.Source>();
        var domain = Domains.traitLink(id);
        if (domain != null) {
            sources.add(new TraitPropagation.Source(inputs.getOrDefault(domain.base(), TraitSet.EMPTY),
                    domain.differences(), domain.required()));
        }
        var physical = SubstanceGroups.physicalSource(id);
        if (physical != null && !physical.equals(id)
                && (domain == null || !physical.equals(domain.base()))) {
            sources.add(new TraitPropagation.Source(inputs.getOrDefault(physical, TraitSet.EMPTY), Set.of(), Set.of()));
        }
        var alloy = AlloyHolder.byResult(id);
        var recipe = alloy == null ? TraitPropagation.recipe(id, RecipeGraph.edgesOf(id), inputs, rules)
                : alloy.bundle().mixTraits(TraitRuleSpec.WeightBasis.COUNT,
                        name -> inputs.get(ResourceLocation.tryParse(name)), rules);
        return TraitPropagation.reconcile(inputs.getOrDefault(id, TraitSet.EMPTY), sources, recipe);
    }

    public static int seed() {
        if (!BindingCompile.active()) {
            throw new IllegalStateException("Outside binding compilation");
        }

        int count = 0;

        for (var entry : CompositionStore.allIdentities().entrySet()) {
            var id = entry.getKey();
            var identity = entry.getValue();
            var declared = TraitRules.resolve(id);

            if (!declared.issues().isEmpty()) {
                Elesora.LOGGER.warn(
                        "Trait assignment conflict {}: {}", id, declared.issues());
                continue;
            }

            var merged = identity.traits()
                    .mergeCompatible(declared.traits());

            if (merged.isEmpty()) {
                Elesora.LOGGER.warn("Trait identity conflict: {}", id);
                continue;
            }

            if (!merged.get().equals(identity.traits())) {
                CompositionStore.putIdentity(id,
                        new BindingIdentity(identity.species(), merged.get()));
                count++;
            }
        }
        return count;
    }
}
