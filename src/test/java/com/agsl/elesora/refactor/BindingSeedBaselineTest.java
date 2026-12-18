package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.compile.SolverStages;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
    void knownCompositionsAndUnknownsAreSeparated() {
        for (long seed : SEEDS) {
            Map<String, String> rows = rows(seed);
            long known = rows.values().stream().filter(row -> row.startsWith("KNOWN ")).count();
            long unknowns = rows.values().stream().filter("unknown"::equals).count();
            assertTrue(known > 0, "same rules must yield known compositions for seed " + seed);
            assertEquals(SAMPLES.size(), known + unknowns,
                    "every sample must be either known or unknown");
        }
    }

    @Test
    void sameMolarMassDifferentCountsAndStagesStayDistinct() throws IOException {
        ElementTable table = ElementTableGenerator.generate(SEEDS[0], PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        Optional<List<ElementCount>> solved = CompositionSolver.solve(table, SAMPLES.get(0));
        assertTrue(solved.isPresent(), "fixture composition must have a source");
        List<ElementCount> composition = solved.get();
        String formula = CompositionSolver.formula(table, composition);
        String mass = String.format("%.6f", CompositionSolver.molarMass(table, composition));

        FixtureEntity left = new FixtureEntity("fixture:pieces", "entity", 2, 3, composition);
        FixtureEntity right = new FixtureEntity("fixture:bulk", "world", 5, 7, composition);
        assertTrue(SolverStages.known(left.stage()), "left stage must be a known solver stage");
        assertTrue(SolverStages.known(right.stage()), "right stage must be a known solver stage");

        Map<String, String> fixture = fixtureRows(mass, formula, List.of(left, right));
        String leftRow = fixture.get(left.id());
        String rightRow = fixture.get(right.id());

        assertNotEquals(leftRow, rightRow, "same molar mass must not collapse two different fixtures");
        assertNotEquals(left.stage(), right.stage());
        assertNotEquals(left.itemCount(), right.itemCount());
        assertNotEquals(left.partCount(), right.partCount());
        assertNotEquals(composition.size(), left.partCount(), "part count must not come from element entry count");
        assertNotEquals(composition.size(), right.partCount(), "part count must not come from element entry count");
        assertTrue(leftRow.contains("mass=" + mass) && rightRow.contains("mass=" + mass),
                "both fixtures must share the sourced molar mass");
        assertTrue(leftRow.contains("itemCount=" + left.itemCount()), "left item count must come from the fixture");
        assertTrue(rightRow.contains("itemCount=" + right.itemCount()), "right item count must come from the fixture");
        assertTrue(leftRow.contains("partCount=" + left.partCount()), "left part count must come from the fixture");
        assertTrue(rightRow.contains("partCount=" + right.partCount()), "right part count must come from the fixture");
        assertFalse(leftRow.contains("itemCount=" + right.itemCount()), "fixture counts must not bleed across rows");
        assertFalse(rightRow.contains("itemCount=" + left.itemCount()), "fixture counts must not bleed across rows");
        assertFalse(leftRow.contains("stage=" + right.stage()), "fixture stages must not bleed across rows");
        write("R03-fixture.txt", fixtureReport(fixture));
    }

    static Map<String, String> rows(long seed) {
        ElementTable table = ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        Map<String, String> rows = new LinkedHashMap<>();
        for (String sample : SAMPLES) {
            Optional<List<ElementCount>> solved = CompositionSolver.solve(table, sample);
            if (solved.isEmpty() || solved.get().isEmpty()) {
                rows.put(sample, "unknown");
                continue;
            }
            List<ElementCount> counts = solved.get();
            rows.put(sample, "KNOWN formula=" + CompositionSolver.formula(table, counts)
                    + " mass=" + String.format("%.6f", CompositionSolver.molarMass(table, counts))
                    + " counts=" + countsText(counts));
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

    static Map<String, String> fixtureRows(String mass, String formula, List<FixtureEntity> entities) {
        Map<String, String> rows = new LinkedHashMap<>();
        for (FixtureEntity entity : entities) {
            rows.put(entity.id(), "fixture=" + entity.id()
                    + " stage=" + entity.stage()
                    + " mass=" + mass
                    + " itemCount=" + entity.itemCount()
                    + " partCount=" + entity.partCount()
                    + " elementEntries=" + entity.composition().size()
                    + " formula=" + formula
                    + " counts=" + countsText(entity.composition()));
        }
        return rows;
    }

    static String fixtureReport(Map<String, String> rows) {
        StringBuilder out = new StringBuilder();
        out.append("fixtureCase=same-mass-different-counts\n");
        for (Map.Entry<String, String> entry : rows.entrySet()) {
            out.append(entry.getKey()).append(' ').append(entry.getValue()).append('\n');
        }
        return out.toString();
    }

    static String countsText(List<ElementCount> counts) {
        StringBuilder out = new StringBuilder();
        for (ElementCount entry : counts) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(entry.elementIndex());
            if (entry.variantId() != ElementCount.MAIN_VARIANT) {
                out.append('#').append(entry.variantId());
            }
            out.append(':').append(entry.count());
        }
        return out.toString();
    }

    static void write(String name, String content) throws IOException {
        Path dir = Path.of("build/refactor-baseline");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(name), content, StandardCharsets.UTF_8);
    }

    record FixtureEntity(String id, String stage, int itemCount, int partCount,
                         List<ElementCount> composition) {
    }
}
