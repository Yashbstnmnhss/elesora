package com.agsl.elesora.binding.biology;

import com.agsl.elesora.binding.trait.TraitMath;
import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BiologyTraitProjectionTest {
    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    @Test
    void biologicalProjectionDoesNotConfuseLootSourceWithBiologicalOrigin() {
        var organ = id("elesora:biological_organ");
        var species = id("elesora:biological_species");
        var environment = id("elesora:biological_environment");
        var rules = Map.of(organ, rule(organ), species, rule(species), environment, rule(environment));
        var value = new Biomass.Composition(id("elesora:fish"), id("elesora:aquatic"), Biomass.Size.SMALL,
                1, List.of(new ElementCount(0, 1)));
        var projected = BiologyTraitProjection.project(value, rules);
        assertFalse(projected.values().containsKey(species));
        assertEquals(new TraitValue.Symbol(id("elesora:fish")), projected.values().get(organ));
        assertEquals(new TraitValue.Symbol(id("elesora:aquatic")), projected.values().get(environment));
        assertEquals(TraitSet.EMPTY, BiologyTraitProjection.project(null, rules));
    }

    private static TraitRuleSpec rule(ResourceLocation id) {
        return new TraitRuleSpec(id, TraitRuleSpec.Kind.SYMBOL, 0, TraitMath.Operation.EQUAL,
                TraitRuleSpec.WeightBasis.NONE, List.of());
    }
}
