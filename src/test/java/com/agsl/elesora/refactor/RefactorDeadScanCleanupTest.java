package com.agsl.elesora.refactor;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorDeadScanCleanupTest {
    private static final Path JAVA = Path.of("src/main/java");
    private static final Path LISTENER =
            Path.of("src/main/java/com/agsl/elesora/rules/RulesReloadListener.java");
    private static final Path PUBLICATION =
            Path.of("src/main/java/com/agsl/elesora/rules/RulePublication.java");
    private static final Path DATA = Path.of("src/main/resources/data/elesora");
    private static final List<String> DELETED = List.of("hasPublished");
    private static final List<String> OLD_SCAN_MARKERS = List.of(
            "manager.listResourceStacks(",
            "getFirst()",
            "getResourceAsStream",
            "StorageRelations.validate(",
            "BiologyAudit.audit(",
            "ReservoirRules.warnings(",
            "snapshot.binding().validate()",
            "snapshot.containers().validate()",
            "contentHash = views.contentHash()");
    private static final List<String> CURRENT_SCAN_MARKERS = List.of(
            "RuleResources.collect(",
            "RuleResources.collectByNamespace(",
            "RuleResources.get(",
            "loadTree(manager, \"binding\")",
            "loadProviders(manager, \"binding/value\", \"values\")",
            "loadProviders(manager, \"binding/count\", \"counts\")",
            "decodeAll(tree,",
            "publishFood(writtenSlices)",
            "LootTagCollector.clear()");
    private static final Set<String> TOP_LEVEL = Set.of(
            "binding", "lang", "loot_table", "preds", "recipe", "rules", "structure", "tags");

    @Test
    void deletedIdentifiersHaveNoResidueInSource() throws IOException {
        for (String identifier : DELETED) {
            assertFalse(sourceContains(identifier), "deleted identifier still in source: " + identifier);
        }
        assertTrue(Files.exists(JAVA.resolve("com/agsl/elesora/rules/VersionInput.java")),
                "VersionInput is retained: R18 BindingSavedData depends on it");
    }

    @Test
    void supersededScanBranchesHaveNoResidueInListener() throws IOException {
        String src = Files.readString(LISTENER, StandardCharsets.UTF_8);
        for (String marker : OLD_SCAN_MARKERS) {
            assertFalse(src.contains(marker), "old scan branch residue: " + marker);
        }
        assertFalse(bodyOf(src, "collectNames").contains("LootTagCollector"),
                "collectNames must not write loot tags directly");
        assertFalse(bodyOf(src, "reload").contains("FoodSystem.set"),
                "food holders must be set only on publish");
        assertFalse(Files.readString(PUBLICATION, StandardCharsets.UTF_8).contains("hasPublished"),
                "publication query residue");
    }

    @Test
    void currentScanBranchesRemainReferenced() throws IOException {
        String src = Files.readString(LISTENER, StandardCharsets.UTF_8);
        for (String marker : CURRENT_SCAN_MARKERS) {
            assertTrue(src.contains(marker), "current scan branch missing: " + marker);
        }
        for (String method : List.of("loadTree", "loadProviders", "loadPredicates", "loadContainers",
                "loadObservables", "loadAxes", "loadVolumes", "loadMineralRules", "loadItems",
                "loadFoodOverrides", "loadRecipeJson", "loadLootItems", "decodeAll", "keyOf",
                "itemIdOf", "foodOverrideIdOf", "entityFromLootTable")) {
            assertFalse(bodyOf(src, method).isEmpty(), "referenced scan method missing: " + method);
        }
    }

    @Test
    void threeResourceCategoriesStillMatchDisk() throws IOException {
        assertTrue(Files.isDirectory(DATA), "datapack directory not available");
        Set<String> categories = new LinkedHashSet<>();
        try (Stream<Path> walk = Files.list(DATA)) {
            for (String name : walk.filter(Files::isDirectory)
                    .map(dir -> dir.getFileName().toString()).sorted().toList()) {
                categories.add(name);
            }
        }
        assertTrue(categories.containsAll(Set.of("preds", "rules", "binding")),
                "three resource categories incomplete: " + categories);
        assertTrue(TOP_LEVEL.containsAll(categories), "unexpected top-level directory: " + categories);
        for (String category : List.of("preds", "rules", "binding")) {
            long count;
            try (Stream<Path> walk = Files.walk(DATA.resolve(category))) {
                count = walk.filter(Files::isRegularFile)
                        .filter(path -> path.toString().endsWith(".json")).count();
            }
            assertTrue(count > 0, "empty disk keys: " + category);
        }
    }

    private static boolean sourceContains(String identifier) throws IOException {
        if (!Files.isDirectory(JAVA)) {
            return false;
        }
        Pattern needle = Pattern.compile("\\b" + Pattern.quote(identifier) + "\\b");
        try (Stream<Path> walk = Files.walk(JAVA)) {
            for (Path path : walk.filter(file -> file.toString().endsWith(".java")).toList()) {
                if (needle.matcher(Files.readString(path, StandardCharsets.UTF_8)).find()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String bodyOf(String src, String methodName) {
        Pattern declaration = Pattern.compile("\\b(?:private|public)\\s+(?:static\\s+)?[^\\n;{]*\\b"
                + Pattern.quote(methodName) + "\\s*\\(");
        Matcher matcher = declaration.matcher(src);
        if (!matcher.find()) {
            return "";
        }
        int open = src.indexOf('{', matcher.end());
        if (open < 0) {
            return "";
        }
        int depth = 0;
        boolean inString = false;
        boolean inChar = false;
        boolean escape = false;
        for (int i = open; i < src.length(); i++) {
            char c = src.charAt(i);
            if (escape) {
                escape = false;
            } else if (inString) {
                if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (inChar) {
                if (c == '\\') {
                    escape = true;
                } else if (c == '\'') {
                    inChar = false;
                }
            } else if (c == '"') {
                inString = true;
            } else if (c == '\'') {
                inChar = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return src.substring(open, i + 1);
                }
            }
        }
        return "";
    }
}
