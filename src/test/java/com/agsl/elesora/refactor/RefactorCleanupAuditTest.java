package com.agsl.elesora.refactor;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorCleanupAuditTest {
    static final Path BRIDGE = Path.of(
            "src/main/java/com/agsl/elesora/platform/spi/OverrideHooks.java");
    static final Set<String> REMOVED = Set.of(
            "OverrideHooks", "ProcessOverride", "RecipeOverride", "LootOverride", "Outcome",
            "platform.spi");
    static final Set<String> TEXT_EXTENSIONS = Set.of(
            ".java", ".json", ".txt", ".toml", ".md", ".cfg", ".properties", ".mcmeta");
    static final Set<String> SCAN_ROOTS = Set.of(
            "src/main/java", "src/test/java", "src/main/resources", "src/test/resources",
            "src/generated/resources", "src/main/templates");
    static final Path BASELINE = Path.of(
            "src/test/resources/refactor/package-dependency-baseline.txt");

    @Test
    void removedBridgeHasNoSourceResourceOrReflectionResidue() throws IOException {
        assertFalse(Files.exists(BRIDGE), "removed bridge file must be gone: " + BRIDGE);
        List<String> hits = new ArrayList<>();
        for (String root : SCAN_ROOTS) {
            Path base = Path.of(root);
            if (!Files.isDirectory(base)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(base)) {
                for (Path path : walk.filter(Files::isRegularFile).sorted().toList()) {
                    String name = path.getFileName().toString();
                    if (name.equals("RefactorCleanupAuditTest.java")) {
                        continue;
                    }
                    int dot = name.lastIndexOf('.');
                    if (dot < 0 || !TEXT_EXTENSIONS.contains(name.substring(dot))) {
                        continue;
                    }
                    String text = Files.readString(path, StandardCharsets.UTF_8);
                    for (String identifier : REMOVED) {
                        if (text.contains(identifier)) {
                            hits.add(path.toString().replace('\\', '/') + " -> " + identifier);
                        }
                    }
                }
            }
        }
        assertTrue(hits.isEmpty(), "removed bridge must leave no source/resource/reflection trace: " + hits);
    }

    @Test
    void r02BaselineDropsOnlyResolvedReverseEdges() throws IOException {
        List<String> lines = Files.readAllLines(BASELINE, StandardCharsets.UTF_8);
        List<String> entries = lines.stream()
                .map(String::trim)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .toList();
        assertEquals(54, entries.size(), "R48 must only shrink the R02 baseline, 56 -> 54");
        assertFalse(entries.contains("substance/ElementTable -> binding"),
                "R21 resolved the ElementTable -> binding edge");
        assertFalse(entries.contains("substance/WorldTableFactory -> binding"),
                "R22 resolved the WorldTableFactory -> binding edge");
        for (String entry : entries) {
            assertFalse(entry.startsWith("substance/ElementTable ->"),
                    "no ElementTable reverse edge may remain: " + entry);
            assertFalse(entry.startsWith("substance/WorldTableFactory ->"),
                    "no WorldTableFactory reverse edge may remain: " + entry);
        }
    }

    @Test
    void resolvedClassesNoLongerReferenceBinding() throws IOException {
        for (String relative : List.of("substance/element/ElementTable.java",
                "substance/element/WorldTableFactory.java")) {
            Path path = Path.of("src/main/java/com/agsl/elesora", relative);
            assertTrue(Files.isRegularFile(path), "expected resolved source: " + relative);
            String text = Files.readString(path, StandardCharsets.UTF_8);
            assertFalse(text.contains("com.agsl.elesora.binding"),
                    "resolved class must not reference binding: " + relative);
        }
    }
}
