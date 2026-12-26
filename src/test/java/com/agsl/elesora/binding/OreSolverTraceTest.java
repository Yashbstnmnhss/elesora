package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.OreView;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreSolverTraceTest {
    private static final long SEED = 4242L;
    private static final Path DATA = Path.of("src/main/resources/data/elesora/binding");

    @Test
    void oreSamplingDependsOnlyOnWorldSeedAndOreIdentity() {
        var a = id("a");
        var b = id("b");
        assertEquals(OreView.sampleSeed(SEED, a), OreView.sampleSeed(SEED, a));
        assertNotEquals(OreView.sampleSeed(SEED, a), OreView.sampleSeed(SEED, b));
        assertNotEquals(OreView.sampleSeed(SEED, a), OreView.sampleSeed(SEED + 1, a));
    }

    @AfterEach
    void cleanup() {
        CompositionStore.clear();
        CompositionSolver.clear();
        CompositionSolver.stampRules(0L);
    }

    private static ElementTable table() {
        return ElementTableGenerator.generate(SEED, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("test", path);
    }

    private static List<Map<String, Double>> profiles() throws IOException {
        List<Map<String, Double>> result = new ArrayList<>();
        try (Stream<Path> files = Files.list(DATA.resolve("projection"))) {
            for (Path path : files.filter(item -> item.toString().endsWith(".json"))
                    .sorted().toList()) {
                JsonObject json = JsonParser.parseString(
                        Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
                JsonObject rules = json.getAsJsonObject("profile");
                if (rules != null && rules.has("cohesion") && rules.has("reactivity")) {
                    result.add(Map.of("cohesion", rules.get("cohesion").getAsDouble(),
                            "reactivity", rules.get("reactivity").getAsDouble()));
                }
            }
        }
        return List.copyOf(result);
    }

    @Test
    void oreConstraintFlowsFromSeedAndRulesThroughCompositionToGangueAndResidual() throws IOException {
        ElementTable table = table();
        List<Map<String, Double>> rules = profiles();
        assertTrue(rules.size() >= 2, "at least two projection profiles are needed for the trace");
        Map<String, Double> oreRules = rules.getFirst();
        List<ElementCount> ore = CompositionSolver.solve(table, "test:ore_family", oreRules).orElseThrow();
        assertEquals(ore, CompositionSolver.solve(table, "test:ore_family", oreRules).orElseThrow(),
                "same seed and rules must replay the same composition");
        assertFalse(ore.isEmpty());

        double oreCohesion = CompositionSolver.mean(table, ore, "cohesion");
        List<ElementCount> metal = null;
        for (int index = 1; index < rules.size(); index++) {
            List<ElementCount> candidate = CompositionSolver.solve(
                    table, "test:metal_family_" + index, rules.get(index)).orElseThrow();
            if (candidate.isEmpty()) {
                continue;
            }
            if (Math.abs(CompositionSolver.mean(table, candidate, "cohesion") - oreCohesion) > 1.0e-9) {
                metal = candidate;
                break;
            }
        }
        assertTrue(metal != null, "datapack profiles must provide a distinguishable ore/metal constraint");
        assertNotEquals(ore, metal);

        ResourceLocation oreId = id("ore");
        ResourceLocation metalId = id("metal");
        ResourceLocation gangueId = id("gangue");
        CompositionStore.put(oreId, ore);
        CompositionStore.put(metalId, metal);
        CompositionStore.put(gangueId, List.of(new ElementCount(0, 1)));

        double grade = OreView.mineralFraction(table, oreId, metalId);
        assertTrue(Double.isFinite(grade) && grade >= 0.0 && grade <= 1.0,
                "grade derived from the solved composition must be a finite fraction: " + grade);

        Bundle oreBundle = Bundle.normalize(Map.of("gangue", 1.0 - grade, "mineral", Math.max(grade, 1.0e-9)));
        double total = oreBundle.fractionOf("gangue") + oreBundle.fractionOf("mineral");
        assertEquals(1.0, total, 1.0e-9, "gangue + mineral fractions must normalize");
        double oreMass = CompositionSolver.molarMass(table, ore);
        double metalMass = CompositionSolver.molarMass(table, metal);
        double residual = oreMass - grade * metalMass;
        assertTrue(Double.isFinite(residual),
                "residual source must be computable from the solved ore mass and grade");
        System.out.println("C01 trace seed=" + SEED
                + " ore=" + CompositionSolver.formula(table, ore)
                + " metal=" + CompositionSolver.formula(table, metal)
                + " oreCohesion=" + oreCohesion
                + " metalCohesion=" + CompositionSolver.mean(table, metal, "cohesion")
                + " grade=" + grade + " oreMass=" + oreMass + " metalMass=" + metalMass
                + " residual=" + residual);
    }
}
