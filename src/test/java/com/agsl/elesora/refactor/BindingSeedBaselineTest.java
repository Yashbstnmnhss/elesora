package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.binding.CompositionSolver;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BindingSeedBaselineTest {
    static final long[] SEEDS = {0L, 3854815890466530797L};
    static final List<String> SAMPLES = List.of(
            "minecraft:raw_iron", "minecraft:raw_gold", "minecraft:raw_copper",
            "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:netherite_ingot",
            "minecraft:bucket", "minecraft:water_bucket");

    @Test
    void sameSeedRerunsIdentically() throws IOException {
        for (long seed : SEEDS) {
            String first = report(seed);
            String second = report(seed);
            assertEquals(first, second, "same world seed must produce an identical report: " + seed);
            write("R03-seed-" + seed + ".txt", first);
        }
    }

    @Test
    void samplesCoverRequiredKindsAndReportUnknowns() {
        for (long seed : SEEDS) {
            Map<String, String> rows = rows(seed);
            for (String sample : SAMPLES) {
                assertTrue(rows.containsKey(sample), "missing sample for seed " + seed + ": " + sample);
                assertFalse(rows.get(sample).isEmpty(), "empty row for " + sample);
            }
        }
    }

    @Test
    void stageHitsAndUnknownsAreSeparated() {
        for (long seed : SEEDS) {
            Map<String, String> rows = rows(seed);
            long hits = rows.values().stream().filter(row -> row.startsWith("BOUND")).count();
            long unknowns = rows.values().stream().filter(row -> row.startsWith("UNKNOWN")).count();
            assertTrue(hits > 0, "same rules must yield stage hits for seed " + seed);
            assertEquals(SAMPLES.size(), hits + unknowns,
                    "every sample must be either a stage hit or an unknown");
        }
    }

    static Map<String, String> rows(long seed) {
        ElementTable table = ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        Map<String, String> rows = new LinkedHashMap<>();
        for (String sample : SAMPLES) {
            var composition = CompositionSolver.solve(table, sample);
            if (composition.isEmpty() || composition.get().isEmpty()) {
                rows.put(sample, "UNKNOWN stage=none formula= mass=0 parts=0 amount=0");
                continue;
            }
            List<?> counts = composition.get();
            String formula = CompositionSolver.formula(table, composition.get());
            double mass = CompositionSolver.molarMass(table, composition.get());
            Binding binding = Binding.of(Resource(sample), sample,
                    Bundle.of(sample, 1.0), formula, mass, List.of(sample));
            rows.put(sample, "BOUND stage=direct formula=" + formula
                    + " mass=" + String.format("%.6f", mass)
                    + " parts=" + counts.size()
                    + " amount=" + String.format("%.6f", mass)
                    + " text=" + compositionText(binding.composition()));
        }
        return rows;
    }

    static String report(long seed) {
        StringBuilder out = new StringBuilder();
        out.append("seed=").append(seed).append('\n');
        for (Map.Entry<String, String> entry : rows(seed).entrySet()) {
            out.append(entry.getKey()).append(' ').append(entry.getValue()).append('\n');
        }
        return out.toString();
    }

    static String compositionText(Bundle bundle) {
        if (bundle.fractions().isEmpty()) {
            return "(none)";
        }
        return bundle.fractions().entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> String.format("%.1f%% %s", entry.getValue() * 100.0, entry.getKey()))
                .reduce((left, right) -> left + " | " + right).orElse("(none)");
    }

    static net.minecraft.resources.ResourceLocation Resource(String id) {
        return net.minecraft.resources.ResourceLocation.parse(id);
    }

    static void write(String name, String content) throws IOException {
        Path dir = Path.of("build/refactor-baseline");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(name), content, StandardCharsets.UTF_8);
    }
}
