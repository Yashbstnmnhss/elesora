package com.agsl.elesora.binding.biology;

import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.TreeMap;

public final class BiologyTraitProjection {
    private static final ResourceLocation ORGAN = ResourceLocation.parse("elesora:biological_organ");
    private static final ResourceLocation ENVIRONMENT = ResourceLocation.parse("elesora:biological_environment");

    private BiologyTraitProjection() {
    }

    public static TraitSet of(ResourceLocation target, Map<ResourceLocation, TraitRuleSpec> rules) {
        return project(Biomass.generated(target), rules);
    }

    static TraitSet project(Biomass.Composition biology, Map<ResourceLocation, TraitRuleSpec> rules) {
        if (biology == null || !biology.resolved()) {
            return TraitSet.EMPTY;
        }
        var values = new TreeMap<ResourceLocation, TraitValue>();
        put(values, rules, ORGAN, biology.organ());
        put(values, rules, ENVIRONMENT, biology.environment());
        return new TraitSet(values);
    }

    private static void put(Map<ResourceLocation, TraitValue> values, Map<ResourceLocation, TraitRuleSpec> rules,
                            ResourceLocation key, ResourceLocation id) {
        if (id == null) {
            return;
        }
        var rule = rules.get(key);
        var value = new TraitValue.Symbol(id);
        if (rule != null && rule.accepts(value)) {
            values.put(key, value);
        }
    }
}
