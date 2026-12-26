package com.agsl.elesora.binding.trait;

import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.Bundle;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TraitMixtureTest {
    private static final ResourceLocation COUNT = id("count_value");
    private static final ResourceLocation MASS = id("mass_value");
    private static final ResourceLocation MOLES = id("mole_value");
    private static final ResourceLocation SPECIES = id("species");
    private static final ResourceLocation A = id("a");
    private static final ResourceLocation B = id("b");

    private static ResourceLocation id(String path) {
        return ResourceLocation.parse("elesora:" + path);
    }

    private static TraitRuleSpec rule(ResourceLocation key, String basis) {
        return TraitRuleSpec.decode(JsonParser.parseString("""
                {"id":"%s","kind":"scalar","operation":"weighted_mean","weight_basis":"%s"}
                """.formatted(key, basis))).getOrThrow();
    }

    private static TraitSet values(double value) {
        return new TraitSet(Map.of(COUNT, new TraitValue.Scalar(value), MASS, new TraitValue.Scalar(value),
                MOLES, new TraitValue.Scalar(value)));
    }

    @Test
    void eachDimensionUsesItsOwnExplicitPhysicalQuantity() {
        var rules = Map.of(COUNT, rule(COUNT, "count"), MASS, rule(MASS, "mass"), MOLES, rule(MOLES, "moles"));
        var a = new TraitMath.Component(values(0), Map.of(TraitRuleSpec.WeightBasis.COUNT, 1.0,
                TraitRuleSpec.WeightBasis.MASS, 3.0, TraitRuleSpec.WeightBasis.MOLES, 2.0));
        var b = new TraitMath.Component(values(100), Map.of(TraitRuleSpec.WeightBasis.COUNT, 3.0,
                TraitRuleSpec.WeightBasis.MASS, 1.0, TraitRuleSpec.WeightBasis.MOLES, 2.0));
        var result = TraitMath.mixByBasis(List.of(a,b), rules);
        assertEquals(result, TraitMath.mixByBasis(List.of(b,a), rules));
        assertTrue(result.issues().isEmpty());
        assertEquals(new TraitValue.Scalar(75), result.traits().values().get(COUNT));
        assertEquals(new TraitValue.Scalar(25), result.traits().values().get(MASS));
        assertEquals(new TraitValue.Scalar(50), result.traits().values().get(MOLES));
    }

    @Test
    void alloyCountBundleCannotPretendToBeMassOrMoleFractions() {
        var alloy = new AlloySpec(id("alloy"), List.of(new AlloySpec.Component(A, 1), new AlloySpec.Component(B, 3)),
                AlloySpec.DEFAULT_ROLE);
        var rules = Map.of(COUNT, rule(COUNT, "count"), MASS, rule(MASS, "mass"), MOLES, rule(MOLES, "moles"));
        var input = Map.of(A.toString(), values(0), B.toString(), values(100));
        var result = alloy.bundle().mixTraits(TraitRuleSpec.WeightBasis.COUNT, input::get, rules);
        assertEquals(new TraitSet(Map.of(COUNT, new TraitValue.Scalar(75))), result.traits());
        assertEquals(Map.of(MASS, TraitMath.Issue.MISSING_WEIGHT, MOLES, TraitMath.Issue.MISSING_WEIGHT), result.issues());
    }

    @Test
    void missingComponentIsNotDroppedAndUnspecifiedBasisCannotProduceAverage() {
        var bundle = Bundle.normalize(Map.of(A.toString(), 1.0, B.toString(), 1.0));
        var rule = Map.of(COUNT, rule(COUNT, "count"));
        var a = new TraitSet(Map.of(COUNT, new TraitValue.Scalar(12)));
        var result = bundle.mixTraits(TraitRuleSpec.WeightBasis.COUNT, name -> name.equals(A.toString()) ? a : null, rule);
        assertEquals(TraitSet.EMPTY, result.traits());
        assertEquals(Map.of(COUNT, TraitMath.Issue.MISSING_INPUT), result.issues());
        var unspecified = bundle.mixTraits(TraitRuleSpec.WeightBasis.NONE, name -> a, rule);
        assertEquals(Map.of(COUNT, TraitMath.Issue.MISSING_WEIGHT), unspecified.issues());
    }

    @Test
    void equalSymbolDoesNotNeedWeightsAndDifferentSpeciesDoNotAverage() {
        var spec = new TraitRuleSpec(SPECIES, TraitRuleSpec.Kind.SYMBOL, 0, TraitMath.Operation.EQUAL,
                TraitRuleSpec.WeightBasis.NONE, List.of());
        var a = new TraitMath.Component(new TraitSet(Map.of(SPECIES, new TraitValue.Symbol(A))), Map.of());
        var b = new TraitMath.Component(new TraitSet(Map.of(SPECIES, new TraitValue.Symbol(B))), Map.of());
        assertEquals(a.traits(), TraitMath.mixByBasis(List.of(a,a), Map.of(SPECIES,spec)).traits());
        assertEquals(Map.of(SPECIES, TraitMath.Issue.INCOMPATIBLE), TraitMath.mixByBasis(List.of(a,b), Map.of(SPECIES,spec)).issues());
    }
}
