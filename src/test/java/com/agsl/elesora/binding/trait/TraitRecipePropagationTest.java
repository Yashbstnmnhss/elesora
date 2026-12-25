package com.agsl.elesora.binding.trait;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.compile.TraitCompile;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class TraitRecipePropagationTest {
    private static final ResourceLocation WOOD = id("wood_species");
    private static final ResourceLocation OUT = id("output");
    private static final ResourceLocation A = id("a");
    private static final ResourceLocation B = id("b");
    private static final TraitValue OAK = new TraitValue.Symbol(id("oak"));
    private static final TraitValue BIRCH = new TraitValue.Symbol(id("birch"));

    private static ResourceLocation id(String path) {
        return ResourceLocation.parse("elesora:" + path);
    }

    private static TraitRuleSpec spec(String json) {
        return TraitRuleSpec.decode(JsonParser.parseString(json)).getOrThrow();
    }

    private static final TraitRuleSpec RULE = spec("""
            {"id":"elesora:wood_species","kind":"symbol","operation":"equal","weight_basis":"none",
             "recipe_types":["minecraft:crafting","minecraft:stonecutting"]}
            """);

    private static TraitSet wood(TraitValue value) {
        return new TraitSet(Map.of(WOOD, value));
    }

    private static RecipeGraph.Edge edge(String type, RecipeGraph.Slot... slots) {
        return new RecipeGraph.Edge(OUT, type, 4, List.of(slots), false, null);
    }

    private static RecipeGraph.Slot slot(ResourceLocation... ids) {
        return new RecipeGraph.Slot(List.of(ids));
    }

    private static TraitMath.Result recipe(List<RecipeGraph.Edge> edges, Map<ResourceLocation, TraitSet> inputs) {
        return TraitPropagation.recipe(OUT, edges, inputs, Map.of(WOOD, RULE));
    }

    @Test
    void oneSlotAlternativesWithSameTraitAndRepeatedSlotsPropagate() {
        var result = recipe(List.of(edge("minecraft:crafting", slot(A, B), slot(A))),
                Map.of(A, wood(OAK), B, wood(OAK)));
        assertEquals(wood(OAK), result.traits());
        assertTrue(result.issues().isEmpty());
        assertEquals(Set.of("minecraft:crafting", "minecraft:stonecutting"), RULE.recipeTypes());
    }

    @Test
    void ambiguousAlternativesAndDistinctRecipesDoNotChooseArbitraryWood() {
        var choices = Map.of(A, wood(OAK), B, wood(BIRCH));
        var alternative = recipe(List.of(edge("minecraft:crafting", slot(A, B))), choices);
        var twoRecipes = recipe(List.of(edge("minecraft:crafting", slot(A)), edge("minecraft:crafting", slot(B))), choices);
        for (var result : List.of(alternative, twoRecipes)) {
            assertEquals(TraitSet.EMPTY, result.traits());
            assertEquals(Map.of(WOOD, TraitMath.Issue.INCOMPATIBLE), result.issues());
        }
    }

    @Test
    void unresolvedCandidateCannotBeSilentlyIgnored() {
        var result = recipe(List.of(edge("minecraft:crafting", slot(A, B))), Map.of(A, wood(OAK)));
        assertEquals(TraitSet.EMPTY, result.traits());
        assertEquals(Map.of(WOOD, TraitMath.Issue.MISSING_INPUT), result.issues());
        var unknown = recipe(List.of(edge("minecraft:crafting", slot(A, B))), Map.of());
        assertEquals(TraitSet.EMPTY, unknown.traits());
        assertTrue(unknown.issues().isEmpty());
    }

    @Test
    void unsupportedAlternateTransformationBlocksInferenceAndSelfReferencesAreIgnored() {
        var good = edge("minecraft:crafting", slot(A));
        var cooking = edge("minecraft:smelting", slot(A));
        var self = new RecipeGraph.Edge(OUT, "minecraft:crafting", 1, List.of(slot(OUT)), true, null);
        var inputs = Map.of(A, wood(OAK));
        assertEquals(TraitSet.EMPTY, recipe(List.of(good, cooking), inputs).traits());
        assertEquals(wood(OAK), recipe(List.of(good, self), inputs).traits());
        assertEquals(TraitSet.EMPTY, recipe(List.of(self), inputs).traits());
    }

    @Test
    void aWitnessDoesNotProveEveryAlternativeHasSameTrait() {
        var witnessed = new RecipeGraph.Edge(OUT, "minecraft:crafting", 4, List.of(slot(A, B)), false, A.toString());
        var result = recipe(List.of(witnessed), Map.of(A, wood(OAK), B, wood(BIRCH)));
        assertEquals(TraitSet.EMPTY, result.traits());
        assertEquals(Map.of(WOOD, TraitMath.Issue.INCOMPATIBLE), result.issues());
    }

    @Test
    void truncatedCandidateSetCannotProveConsensus() {
        List<ResourceLocation> candidates = new ArrayList<>();
        var inputs = new TreeMap<ResourceLocation, TraitSet>();
        for (int i = 0; i < RecipeGraph.MAX_CANDIDATES; i++) {
            var candidate = id("candidate_" + i);
            candidates.add(candidate);
            inputs.put(candidate, wood(OAK));
        }
        var result = recipe(List.of(edge("minecraft:crafting", new RecipeGraph.Slot(candidates))), inputs);
        assertEquals(TraitSet.EMPTY, result.traits());
        assertEquals(Map.of(WOOD, TraitMath.Issue.MISSING_INPUT), result.issues());
    }

    @Test
    void defaultRuleDoesNotGrantImplicitRecipePropagation() {
        var noRule = spec("""
                {"id":"elesora:wood_species","kind":"symbol","operation":"equal","weight_basis":"none"}
                """);
        assertTrue(noRule.recipeTypes().isEmpty());
        var result = TraitPropagation.recipe(OUT, List.of(edge("minecraft:crafting", slot(A))),
                Map.of(A, wood(OAK)), Map.of(WOOD, noRule));
        assertEquals(TraitSet.EMPTY, result.traits());
    }

    @Test
    void propagationOutsideCompileIsRejected() {
        assertThrows(IllegalStateException.class, TraitCompile::propagate);
    }
}
