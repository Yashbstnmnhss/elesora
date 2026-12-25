package com.agsl.elesora.binding.trait;

import com.agsl.elesora.binding.compile.TraitCompile;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TraitRuleSpecTest {
    private List<TraitRuleSpec> previous;

    @BeforeEach
    void saveRules() {
        previous = List.copyOf(TraitRules.all().values());
    }

    @AfterEach
    void restoreRules() {
        TraitRules.set(previous);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.parse(name);
    }

    private static TraitRuleSpec decode(String json) {
        return TraitRuleSpec.decode(JsonParser.parseString(json)).getOrThrow();
    }

    @Test
    void shippedWoodSpeciesRuleUsesTypedAssignmentsAndExplicitPredicates() throws IOException {
        var spec = decode(Files.readString(Path.of(
                "src/main/resources/data/elesora/binding/trait/wood_species.json")));
        assertEquals(id("elesora:wood_species"), spec.id());
        assertEquals(TraitRuleSpec.Kind.SYMBOL, spec.kind());
        assertEquals(TraitMath.Operation.EQUAL, spec.operation());
        assertEquals(TraitRuleSpec.WeightBasis.NONE, spec.weightBasis());
        assertEquals(11, spec.assignments().size());
        TraitRules.set(List.of(spec));
        var oak = TraitRules
                .resolve(when -> when.getAsJsonObject().has("tag")
                        && when.getAsJsonObject().get("tag").getAsString().equals("#minecraft:oak_logs"));
        assertEquals(new TraitValue.Symbol(id("minecraft:oak")),
                oak.traits().values().get(spec.id()));
        assertTrue(oak.issues().isEmpty());
    }

    @Test
    void everyShippedColorHasExplicitItemPredicatesWithoutOverlaps() throws IOException {
        var spec = decode(Files.readString(Path.of(
                "src/main/resources/data/elesora/binding/trait/color.json")));
        assertEquals(id("elesora:color"), spec.id());
        assertEquals(16, spec.assignments().size());
        assertEquals(TraitRuleSpec.Kind.VECTOR, spec.kind());
        assertEquals(3, spec.vectorSize());
        assertTrue(spec.accepts(new TraitValue.Vector(List.of(12.5, 200.0, 0.0))));
        assertFalse(spec.accepts(new TraitValue.Vector(List.of(-1.0, 200.0, 0.0))));
        assertFalse(spec.accepts(new TraitValue.Vector(List.of(1.0, 256.0, 0.0))));
        assertFalse(spec.accepts(new TraitValue.Symbol(id("minecraft:red"))));
        TraitRules.set(List.of(spec));
        var targets = new java.util.HashSet<String>();
        for (var assignment : spec.assignments()) {
            var terms = assignment.when().getAsJsonObject().getAsJsonArray("terms");
            assertEquals(13, terms.size());
            for (var term : terms) {
                String target = term.getAsJsonObject().get("id").getAsString();
                assertTrue(targets.add(target), target);
                var resolved = TraitRules.resolve(when -> {
                    for (var candidate : when.getAsJsonObject().getAsJsonArray("terms")) {
                        if (target.equals(candidate.getAsJsonObject().get("id").getAsString())) {
                            return true;
                        }
                    }
                    return false;
                });
                assertEquals(assignment.value(), resolved.traits().values().get(spec.id()));
                assertTrue(resolved.issues().isEmpty());
            }
        }
        assertEquals(208, targets.size());
        assertFalse(targets.contains("minecraft:red_sand"));
    }

    @Test
    void malformedTypesWeightRulesAndVectorLengthsRejected() {
        var badMean = """
                {"id":"elesora:test","kind":"symbol",
                 "operation":"weighted_mean","weight_basis":"mass"}
                """;
        var missingWeight = """
                {"id":"elesora:test","kind":"scalar",
                 "operation":"weighted_mean","weight_basis":"none"}
                """;
        var badVector = """
                {"id":"elesora:test","kind":"vector","vector_size":3,
                 "operation":"weighted_mean","weight_basis":"mass",
                 "assignments":[{"when":{"condition":"elesora:item_id","id":"elesora:test"},
                                 "value":{"type":"vector","value":[1,2]}}]}
                """;
        var missingPredicate = """
                {"id":"elesora:test","kind":"scalar","operation":"equal","weight_basis":"none",
                 "assignments":[{"value":{"type":"scalar","value":1}}]}
                """;
        for (var json : List.of(badMean, missingWeight, badVector, missingPredicate)) {
            assertTrue(TraitRuleSpec.decode(JsonParser.parseString(json)).error().isPresent(), json);
        }
    }

    @Test
    void matchingConflictsAreReportedWithoutChoosingOneValue() {
        var spec = decode("""
                {"id":"elesora:species","kind":"symbol","operation":"equal","weight_basis":"none",
                 "assignments":[
                 {"when":{"condition":"elesora:item_id","id":"elesora:a"},
                  "value":{"type":"symbol","value":"elesora:oak"}},
                 {"when":{"condition":"elesora:item_id","id":"elesora:b"},
                  "value":{"type":"symbol","value":"elesora:birch"}}]}
                """);
        TraitRules.set(List.of(spec));
        var allMatch = TraitRules.resolve(when -> true);
        assertEquals(TraitSet.EMPTY, allMatch.traits());
        assertEquals(Map.of(spec.id(), TraitMath.Issue.INCOMPATIBLE), allMatch.issues());
        var noneMatch = TraitRules.resolve(when -> false);
        assertEquals(TraitSet.EMPTY, noneMatch.traits());
        assertTrue(noneMatch.issues().isEmpty());
    }

    @Test
    void duplicateDefinitionsDoNotReplaceCurrentRules() {
        var spec = decode("""
                {"id":"elesora:test","kind":"scalar","operation":"equal","weight_basis":"none"}
                """);
        TraitRules.set(List.of(spec));
        assertThrows(IllegalArgumentException.class, () -> TraitRules.set(List.of(spec, spec)));
        assertEquals(Map.of(spec.id(), spec), TraitRules.all());
        assertThrows(UnsupportedOperationException.class, () -> TraitRules.all().clear());
    }

    @Test
    void seedingOutsideBindingCompilationIsRejected() {
        assertThrows(IllegalStateException.class, TraitCompile::seed);
    }
}
