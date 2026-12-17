package com.agsl.elesora.refactor;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorRulePathTest {
    private static final Path SOURCE =
            Path.of("src/main/java/com/agsl/elesora/rules/RulesReloadListener.java");
    private static final Path RESOURCE_SOURCE =
            Path.of("src/main/java/com/agsl/elesora/rules/RuleResources.java");
    private static final Path DATA = Path.of("src/main/resources/data/elesora");

    private static final Pattern STACK_DIRECTORY =
            Pattern.compile("(?:listResourceStacks\\(\"|RuleResources\\.(?:collect|collectByNamespace)\\(manager, \")([^\"]+)\"");
    private static final Pattern TREE_CALL =
            Pattern.compile("loadTree\\(manager, \"([^\"]+)\"\\)");
    private static final Pattern PROVIDER_CALL =
            Pattern.compile("loadProviders\\(manager, \"([^\"]+)\", \"([^\"]+)\"\\)");
    private static final Pattern DECODE_TYPE =
            Pattern.compile("decodeAll\\(tree, \"([^\"]+)\"");
    private static final Pattern RULE_PATH =
            Pattern.compile("(?:load|loadRequired)\\(manager, \"(rules/[^\"]+\\.json)\"");

    private static final Map<String, String> SCAN_DIRECTORIES = scanDirectories();

    private static Map<String, String> scanDirectories() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("loadContainers", "binding/container");
        map.put("loadObservables", "binding/observable");
        map.put("loadAxes", "binding/axis");
        map.put("loadVolumes", "binding/volume");
        map.put("loadMineralRules", "binding/ore");
        map.put("loadItems", "binding/item");
        map.put("loadFoodOverrides", "binding/food/overrides");
        map.put("loadRecipeJson", "recipe");
        map.put("loadLootItems", "loot_table");
        return map;
    }

    private static Map<String, String> stackLoaders() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("loadTree", "binding");
        map.put("loadProviders", "binding/value");
        map.put("loadPredicates", "preds");
        map.putAll(SCAN_DIRECTORIES);
        return map;
    }

    @Test
    void everyStackDirectoryLiteralHasAMatchingResourceDirectory() throws IOException {
        String src = source();
        LinkedHashSet<String> literals = collect(STACK_DIRECTORY, src);
        Set<String> expected = Set.of("preds", "binding/container", "binding/observable",
                "binding/axis", "binding/volume", "binding/ore", "binding/item",
                "binding/food/overrides", "recipe", "loot_table");
        assertTrue(literals.containsAll(expected),
                "missing stack directory literals: " + missing(expected, literals));
        for (String literal : literals) {
            assertTrue(Files.isDirectory(DATA.resolve(literal)), "no resource directory for " + literal);
        }
        assertEquals(Set.of("binding"), collect(TREE_CALL, src), "loadTree call directory");
        LinkedHashSet<String> providers = new LinkedHashSet<>();
        Matcher matcher = PROVIDER_CALL.matcher(src);
        while (matcher.find()) {
            providers.add(matcher.group(1) + "|" + matcher.group(2));
        }
        assertEquals(Set.of("binding/value|values", "binding/count|counts"), providers,
                "loadProviders call directory/prefix pairs");
        for (String literal : List.of("binding", "binding/value", "binding/count")) {
            assertTrue(Files.isDirectory(DATA.resolve(literal)), "no resource directory for " + literal);
        }
    }

    @Test
    void loadTreeSubtypesCrossCheckDisk() throws IOException {
        String src = source();
        assertTrue(src.contains("loadTree(manager, \"binding\")"));
        assertTrue(src.contains("String prefix = \"binding/\" + type + \"/\";"));
        LinkedHashSet<String> types = collect(DECODE_TYPE, src);
        Set<String> expected = Set.of("projection", "anchor", "contribution", "generated",
                "block_property", "reaction", "role", "medium", "conversion", "domain",
                "container_view", "container_content", "exception", "field", "structure",
                "class", "organ", "environment", "absorbent", "motif", "potion", "firework",
                "source", "alloy", "storage", "geo_environment", "equipment", "variant",
                "niche", "atmosphere");
        assertTrue(types.containsAll(expected), "missing decodeAll types: " + missing(expected, types));
        for (String type : types) {
            assertTrue(Files.isDirectory(DATA.resolve("binding").resolve(type)),
                    "no binding directory for type " + type);
        }
    }

    @Test
    void providerKeyPreservesSubdirectoryAndPrefix() throws IOException {
        String src = source();
        String body = bodyOf(src, "loadProviders");
        assertTrue(body.contains("ResourceLocation.fromNamespaceAndPath(file.getNamespace(),"));
        assertTrue(body.contains("idPrefix + \"/\" + path.substring(directory.length() + 1,"));
        assertTrue(body.contains("path.length() - \".json\".length())"));
    }

    @Test
    void predicateDirectoryAndKeyConversion() throws IOException {
        String src = source();
        assertTrue(src.contains("\"preds\"") && (src.contains("RuleResources.collectByNamespace(")
                || src.contains("listResourceStacks(\"preds\"")));
        String body = bodyOf(src, "loadPredicates");
        assertTrue(body.contains("path.substring(\"preds/\".length(), path.length() - \".json\".length())"));
        assertTrue(body.contains("ResourceLocation.fromNamespaceAndPath(file.getNamespace(), trimmed)"));
        assertTrue(Files.isRegularFile(DATA.resolve("preds/water_not_flammable.json")));
    }

    @Test
    void dedicatedScansCrossCheckDisk() throws IOException {
        String src = source();
        for (Map.Entry<String, String> entry : SCAN_DIRECTORIES.entrySet()) {
            String method = entry.getKey();
            String dir = entry.getValue();
            String body = bodyOf(src, method);
            assertFalse(body.isEmpty(), "method body not found: " + method);
            assertTrue(body.contains("\"" + dir + "\"")
                            && (body.contains("RuleResources.collect(")
                            || body.contains("RuleResources.collectByNamespace(")
                            || body.contains("listResourceStacks(")),
                    method + " must scan " + dir);
            assertTrue(Files.isDirectory(DATA.resolve(dir)), "no resource directory for " + dir);
        }
    }

    @Test
    void singletonRuleFilesCrossCheckDisk() throws IOException {
        String src = source();
        LinkedHashSet<String> paths = collect(RULE_PATH, src);
        assertTrue(paths.contains("rules/periodic_law.json"));
        assertTrue(paths.contains("rules/thermodynamics.json"));
        assertTrue(paths.contains("rules/enchant.json"));
        assertTrue(paths.contains("rules/naming.json"));
        for (String path : paths) {
            assertTrue(Files.isRegularFile(DATA.resolve(path)), "no rule file for " + path);
        }
        assertTrue(src.contains("elesora:rules/forms.json"));
        assertTrue(Files.isRegularFile(DATA.resolve("rules/forms.json")));
        assertTrue(Files.isRegularFile(DATA.resolve("lang/en.json")));
    }

    @Test
    void twoPacksSamePathTakeStackTop() throws IOException {
        String src = source();
        for (Map.Entry<String, String> entry : stackLoaders().entrySet()) {
            String body = bodyOf(src, entry.getKey());
            assertFalse(body.isEmpty(), "method body not found: " + entry.getKey());
            assertTrue(body.contains("stack.getLast().open()") || body.contains("entry.open()"),
                    entry.getKey() + " must open the last resource in the stack");
            assertFalse(body.contains("getFirst()"), entry.getKey() + " must not take stack bottom");
        }
        assertFalse(src.contains("getFirst()"), "no stack loader may take the bottom resource");
        assertTrue(src.contains("loadProviders(manager, \"binding/value\", \"values\")"));
        assertTrue(src.contains("loadProviders(manager, \"binding/count\", \"counts\")"));
    }

    @Test
    void packRemovalUsesStackFallbackBranch() throws IOException {
        String src = source();
        for (String method : stackLoaders().keySet()) {
            String body = bodyOf(src, method);
            assertTrue(body.contains("listResourceStacks(") || body.contains("RuleResources.collect(")
                            || body.contains("RuleResources.collectByNamespace("),
                    method + " must use the stack listing");
            assertTrue(body.contains("isEmpty()") || body.contains("RuleResources.collect(")
                            || body.contains("RuleResources.collectByNamespace("),
                    method + " must skip empty stacks");
            assertFalse(body.contains("getResource("), method + " must not read a single top-only resource");
        }
        assertTrue(bodyOf(src, "loadPredicates").contains("RuleResources.collectByNamespace(")
                || bodyOf(src, "loadPredicates").contains("stack == null || stack.isEmpty()"));
        assertTrue(bodyOf(src, "loadFoodOverrides").contains("RuleResources.collect(")
                || bodyOf(src, "loadFoodOverrides").contains("RuleResources.collectByNamespace(")
                || bodyOf(src, "loadFoodOverrides").contains("stack == null || stack.isEmpty()"));
    }

    @Test
    void namespaceDistinguishesSameLeafName() throws IOException {
        String src = source();
        assertTrue(bodyOf(src, "loadPredicates")
                .contains("ResourceLocation.fromNamespaceAndPath(file.getNamespace(), trimmed)"));
        assertTrue(bodyOf(src, "loadProviders")
                .contains("ResourceLocation.fromNamespaceAndPath(file.getNamespace(),"));
        for (String method : List.of("keyOf", "itemIdOf", "foodOverrideIdOf")) {
            String body = bodyOf(src, method);
            assertFalse(body.isEmpty(), "method body not found: " + method);
            assertTrue(body.contains("tail.substring(0, slash) + \":\" + tail.substring(slash + 1)"),
                    method + " must encode namespace from the first path segment");
        }
        assertTrue(bodyOf(src, "entityFromLootTable")
                .contains("file.getNamespace() + \":\" + tail"));
        assertTrue(Files.isRegularFile(DATA.resolve("binding/item/minecraft/stone.json")));
        assertTrue(Files.isRegularFile(DATA.resolve("binding/food/overrides/minecraft/golden_apple.json")));
    }

    @Test
    void subdirectoryDuplicatesGetDistinctLogicalKeys() throws IOException {
        String src = source();
        assertTrue(bodyOf(src, "loadProviders")
                .contains("idPrefix + \"/\" + path.substring(directory.length() + 1,"));
        assertTrue(bodyOf(src, "decodeAll").contains("\"binding/\" + type + \"/\""));
        for (String method : List.of("keyOf", "itemIdOf", "foodOverrideIdOf")) {
            assertTrue(bodyOf(src, method).contains("int slash = tail.indexOf('/')"),
                    method + " must split on subdirectory");
        }
        assertTrue(Files.isRegularFile(DATA.resolve("binding/contribution/acoustic/wool.json")));
        assertTrue(Files.isRegularFile(DATA.resolve("binding/generated/item/biomass.json")));
        assertTrue(Files.isRegularFile(DATA.resolve("binding/item/minecraft/stone.json")));
    }

    @Test
    void badJsonHasWarnAndSkipBranches() throws IOException {
        String src = source();
        for (String method : stackLoaders().keySet()) {
            String body = bodyOf(src, method);
            assertTrue(body.contains("try (InputStream"), method + " must open in try-with-resources");
            assertTrue(body.contains("catch (Exception"), method + " must catch decode/open failure");
            assertTrue(body.contains("Elesora.LOGGER.warn"), method + " must warn on failure");
        }
        String decode = bodyOf(src, "decodeAll");
        assertTrue(decode.contains("Failed to parse {}"));
        assertTrue(decode.contains("ifPresentOrElse") || decode.contains("RuleValidation"),
                "decodeAll must warn through ifPresentOrElse or the R13 RuleValidation collector");
        String predicates = bodyOf(src, "loadPredicates");
        assertTrue(predicates.contains("expected object or array"));
        assertTrue(bodyOf(src, "loadContainers").contains("container rule {} must be an object"));
        assertTrue(bodyOf(src, "loadItems").contains("bad item binding path: {}"));
        assertTrue(bodyOf(src, "loadFoodOverrides").contains("duplicate food override {}"));
    }

    private static String source() throws IOException {
        assertTrue(Files.isRegularFile(SOURCE), "missing source file " + SOURCE.toAbsolutePath());
        assertTrue(Files.isRegularFile(RESOURCE_SOURCE),
                "missing source file " + RESOURCE_SOURCE.toAbsolutePath());
        return Files.readString(SOURCE, StandardCharsets.UTF_8) + "\n"
                + Files.readString(RESOURCE_SOURCE, StandardCharsets.UTF_8);
    }

    private static LinkedHashSet<String> collect(Pattern pattern, String text) {
        LinkedHashSet<String> values = new LinkedHashSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            values.add(matcher.group(1));
        }
        return values;
    }

    private static Set<String> missing(Set<String> expected, Set<String> actual) {
        Set<String> result = new LinkedHashSet<>(expected);
        result.removeAll(actual);
        return result;
    }

    private static String bodyOf(String src, String methodName) {
        Pattern declaration = Pattern.compile("\\b(?:private|public)\\s+static\\s+[^\\n;{]*\\b"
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
