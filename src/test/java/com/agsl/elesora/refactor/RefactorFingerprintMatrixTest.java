package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class RefactorFingerprintMatrixTest {
    private static final long SEED = 4242L;
    private static final long SALT = 1234567L;
    private static final long BASE_DIGEST = -4397450460129269030L;

    private Map<ResourceLocation, List<RecipeGraph.Edge>> priorEdges;

    static final class Mem implements ResourceManager {
        private final LinkedHashMap<ResourceLocation, List<Resource>> stacks;

        Mem(Map<ResourceLocation, String> sources) {
            stacks = new LinkedHashMap<>();
            sources.forEach((key, body) -> stacks.put(key, List.of(res(body))));
        }

        @Override
        public Set<String> getNamespaces() {
            Set<String> out = new LinkedHashSet<>();
            for (ResourceLocation id : stacks.keySet()) {
                out.add(id.getNamespace());
            }
            return out;
        }

        @Override
        public List<Resource> getResourceStack(ResourceLocation id) {
            return stacks.getOrDefault(id, List.of());
        }

        @Override
        public Map<ResourceLocation, Resource> listResources(String path, Predicate<ResourceLocation> filter) {
            Map<ResourceLocation, Resource> out = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, List<Resource>> entry : stacks.entrySet()) {
                if (under(entry.getKey(), path) && filter.test(entry.getKey()) && !entry.getValue().isEmpty()) {
                    out.put(entry.getKey(), entry.getValue().getLast());
                }
            }
            return out;
        }

        @Override
        public Map<ResourceLocation, List<Resource>> listResourceStacks(String path,
                                                                        Predicate<ResourceLocation> filter) {
            Map<ResourceLocation, List<Resource>> out = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, List<Resource>> entry : stacks.entrySet()) {
                if (under(entry.getKey(), path) && filter.test(entry.getKey())) {
                    out.put(entry.getKey(), entry.getValue());
                }
            }
            return out;
        }

        @Override
        public Stream<PackResources> listPacks() {
            return Stream.empty();
        }

        @Override
        public Optional<Resource> getResource(ResourceLocation id) {
            List<Resource> stack = stacks.get(id);
            if (stack == null || stack.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(stack.getLast());
        }

        private static boolean under(ResourceLocation id, String path) {
            if (path.isEmpty()) {
                throw new IllegalArgumentException("NeoForge rejects empty resource paths");
            }
            String value = id.getPath();
            return value.equals(path) || value.startsWith(path + "/");
        }
    }

    private record Row(String category, boolean digestChanged, boolean elesoraCanonicalChanged,
                       boolean identityChanged, boolean allNamespaceChanged) {
    }

    @BeforeEach
    void captureStatics() throws Exception {
        @SuppressWarnings("unchecked")
        Map<ResourceLocation, List<RecipeGraph.Edge>> current =
                (Map<ResourceLocation, List<RecipeGraph.Edge>>) edgesField().get(null);
        priorEdges = current;
    }

    @AfterEach
    void restoreStatics() throws Exception {
        edgesField().set(null, priorEdges);
    }

    static Resource res(String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return new Resource(null, () -> new ByteArrayInputStream(bytes));
    }

    static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    static Field edgesField() throws Exception {
        Field field = RecipeGraph.class.getDeclaredField("edges");
        field.setAccessible(true);
        return field;
    }

    static long resourceDigest(Map<ResourceLocation, String> resources) throws Exception {
        Method method = RulesReloadListener.class.getDeclaredMethod("hashResources", ResourceManager.class);
        method.setAccessible(true);
        try {
            return (Long) method.invoke(null, new Mem(resources));
        } catch (InvocationTargetException error) {
            throw new AssertionError(error.getCause());
        }
    }

    static String canonical(JsonElement json) {
        if (json.isJsonObject()) {
            TreeMap<String, String> members = new TreeMap<>();
            json.getAsJsonObject().entrySet().forEach(entry ->
                    members.put(entry.getKey(), canonical(entry.getValue())));
            StringBuilder out = new StringBuilder("{");
            for (Map.Entry<String, String> entry : members.entrySet()) {
                if (out.length() > 1) {
                    out.append(',');
                }
                out.append('"').append(entry.getKey()).append("\":").append(entry.getValue());
            }
            return out.append('}').toString();
        }
        if (json.isJsonArray()) {
            StringBuilder out = new StringBuilder("[");
            for (JsonElement element : json.getAsJsonArray()) {
                if (out.length() > 1) {
                    out.append(',');
                }
                out.append(canonical(element));
            }
            return out.append(']').toString();
        }
        return json.toString();
    }

    static String signature(Map<ResourceLocation, String> resources, Predicate<ResourceLocation> filter) {
        TreeMap<String, String> sorted = new TreeMap<>();
        resources.forEach((key, body) -> {
            if (filter.test(key)) {
                sorted.put(key.toString(), canonical(JsonParser.parseString(body)));
            }
        });
        StringBuilder out = new StringBuilder();
        sorted.forEach((key, value) -> out.append(key).append('=').append(value).append(';'));
        return out.toString();
    }

    static boolean presentation(ResourceLocation id) {
        String path = id.getPath();
        return path.equals("rules/palette.json") || path.equals("rules/assets.json")
                || path.equals("rules/notation.json") || path.startsWith("lang/")
                || path.equals("rules/markov_en.json") || path.equals("rules/naming.json");
    }

    static Map<ResourceLocation, String> base() {
        Map<ResourceLocation, String> result = new LinkedHashMap<>();
        result.put(id("elesora:rules/palette.json"),
                "{\"white\":\"#E9ECEC\",\"notation.atom\":\"#3AAFD9\"}");
        result.put(id("elesora:binding/anchor/probe.json"),
                "{\"id\":\"minecraft:iron_ingot\",\"require\":{\"condition\":\"elesora:item_id\","
                        + "\"id\":\"minecraft:iron_ingot\"}}");
        result.put(id("elesora:tags/item/variant/chemical/copper.json"),
                "{\"replace\":false,\"values\":[\"minecraft:copper_block\"]}");
        result.put(id("elesora:preds/probe.json"),
                "{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:water_bucket\"}");
        return result;
    }

    static Map<ResourceLocation, String> whitespaceVariant() {
        Map<ResourceLocation, String> result = new LinkedHashMap<>(base());
        result.put(id("elesora:binding/anchor/probe.json"),
                "{\n  \"id\": \"minecraft:iron_ingot\",\n  \"require\": {\n"
                        + "    \"condition\": \"elesora:item_id\",\n"
                        + "    \"id\": \"minecraft:iron_ingot\"\n  }\n}");
        return result;
    }

    static Map<ResourceLocation, String> colorVariant() {
        Map<ResourceLocation, String> result = new LinkedHashMap<>(base());
        result.put(id("elesora:rules/palette.json"),
                "{\"white\":\"#FFFFFF\",\"notation.atom\":\"#3AAFD9\"}");
        return result;
    }

    static Map<ResourceLocation, String> tagVariant() {
        Map<ResourceLocation, String> result = new LinkedHashMap<>(base());
        result.put(id("elesora:tags/item/variant/chemical/copper.json"),
                "{\"replace\":false,\"values\":[\"minecraft:copper_block\",\"minecraft:copper_ingot\"]}");
        return result;
    }

    static Map<ResourceLocation, String> otherNamespaceVariant() {
        Map<ResourceLocation, String> result = new LinkedHashMap<>(base());
        result.put(id("minecraft:recipe/iron_ingot.json"),
                "{\"type\":\"minecraft:crafting_shaped\",\"result\":{\"id\":\"minecraft:iron_ingot\"}}");
        return result;
    }

    static Map<ResourceLocation, String> identityVariant() {
        Map<ResourceLocation, String> result = new LinkedHashMap<>(base());
        result.put(id("elesora:binding/anchor/probe.json"),
                "{\"id\":\"minecraft:gold_ingot\",\"require\":{\"condition\":\"elesora:item_id\","
                        + "\"id\":\"minecraft:iron_ingot\"}}");
        return result;
    }

    static RecipeGraph.Edge edge(String output, String type, int count, String candidate, String witness) {
        return new RecipeGraph.Edge(id(output), type, count,
                List.of(new RecipeGraph.Slot(List.of(id(candidate)))), false, witness);
    }

    static Map<ResourceLocation, List<RecipeGraph.Edge>> edges() {
        Map<ResourceLocation, List<RecipeGraph.Edge>> result = new LinkedHashMap<>();
        result.put(id("minecraft:iron_ingot"), List.of(edge("minecraft:iron_ingot",
                "minecraft:crafting_shaped", 1, "minecraft:iron_ingot", "minecraft:iron_ingot")));
        result.put(id("minecraft:iron_pickaxe"), List.of(edge("minecraft:iron_pickaxe",
                "minecraft:crafting_shaped", 1, "minecraft:iron_ingot", "minecraft:iron_ingot")));
        return result;
    }

    static Map<ResourceLocation, List<RecipeGraph.Edge>> edges(String candidate, String witness, int count) {
        Map<ResourceLocation, List<RecipeGraph.Edge>> result = new LinkedHashMap<>();
        result.put(id("minecraft:iron_ingot"), List.of(edge("minecraft:iron_ingot",
                "minecraft:crafting_shaped", count, candidate, witness)));
        result.put(id("minecraft:iron_pickaxe"), List.of(edge("minecraft:iron_pickaxe",
                "minecraft:crafting_shaped", 1, "minecraft:iron_ingot", "minecraft:iron_ingot")));
        return result;
    }

    static Map<ResourceLocation, List<RecipeGraph.Edge>> reorderedEdges() {
        Map<ResourceLocation, List<RecipeGraph.Edge>> result = new LinkedHashMap<>();
        result.put(id("minecraft:iron_pickaxe"), List.of(edge("minecraft:iron_pickaxe",
                "minecraft:crafting_shaped", 1, "minecraft:iron_ingot", "minecraft:iron_ingot")));
        result.put(id("minecraft:iron_ingot"), List.of(edge("minecraft:iron_ingot",
                "minecraft:crafting_shaped", 1, "minecraft:iron_ingot", "minecraft:iron_ingot")));
        return result;
    }

    static long composedFingerprint(long seed, long contentHash,
                                    Map<ResourceLocation, List<RecipeGraph.Edge>> graph, long salt)
            throws Exception {
        edgesField().set(null, graph);
        return BindingSavedData.fingerprint(new ElementTable(seed, List.of()), salt, contentHash);
    }

    @Test
    void defaultFingerprintUsesPublishedHash() {
        ElementTable table = new ElementTable(4242L, List.of());
        assertEquals(BindingSavedData.fingerprint(table, 17L, RulesReloadListener.contentHash()),
                BindingSavedData.fingerprint(table, 17L));
    }

    static Row measure(String category, Map<ResourceLocation, String> changed, long baseDigest,
                       String baseElesora, String baseIdentity, String baseAll) throws Exception {
        boolean digestChanged = resourceDigest(changed) != baseDigest;
        boolean elesora = !signature(changed, key -> "elesora".equals(key.getNamespace())).equals(baseElesora);
        boolean identity = !signature(changed,
                key -> "elesora".equals(key.getNamespace()) && !presentation(key)).equals(baseIdentity);
        boolean all = !signature(changed, key -> true).equals(baseAll);
        return new Row(category, digestChanged, elesora, identity, all);
    }

    @Test
    void mergedTagLowerPriorityLayerChangesFingerprint() throws Exception {
        var resources = new Mem(base());
        var tag = id("elesora:tags/item/variant/chemical/copper.json");
        var upper = resources.stacks.get(tag).getLast();
        var method = RulesReloadListener.class.getDeclaredMethod("hashResources", ResourceManager.class);
        method.setAccessible(true);
        resources.stacks.put(tag, List.of(res("{\"values\":[\"minecraft:iron_ingot\"]}"), upper));
        long first = (Long) method.invoke(null, resources);
        resources.stacks.put(tag, List.of(res("{\"values\":[\"minecraft:gold_ingot\"]}"), upper));
        long second = (Long) method.invoke(null, resources);
        assertNotEquals(first, second);
    }

    @Test
    void baselineDigestIsRecorded() throws Exception {
        assertEquals(BASE_DIGEST, resourceDigest(base()),
                "raw hashResources digest of the fixed matrix fixture changed");
    }

    @Test
    void fiveCategoryInputMatrix() throws Exception {
        Map<ResourceLocation, String> base = base();
        long baseDigest = resourceDigest(base);
        String baseElesora = signature(base, key -> "elesora".equals(key.getNamespace()));
        String baseIdentity = signature(base,
                key -> "elesora".equals(key.getNamespace()) && !presentation(key));
        String baseAll = signature(base, key -> true);

        List<Row> actual = List.of(
                measure("whitespace", whitespaceVariant(), baseDigest, baseElesora, baseIdentity, baseAll),
                measure("color", colorVariant(), baseDigest, baseElesora, baseIdentity, baseAll),
                measure("tag", tagVariant(), baseDigest, baseElesora, baseIdentity, baseAll),
                measure("other_namespace_evidence", otherNamespaceVariant(),
                        baseDigest, baseElesora, baseIdentity, baseAll),
                measure("identity_constraint", identityVariant(), baseDigest, baseElesora, baseIdentity, baseAll));

        assertEquals(List.of(
                new Row("whitespace", true, false, false, false),
                new Row("color", true, true, false, true),
                new Row("tag", true, true, true, true),
                new Row("other_namespace_evidence", true, false, false, true),
                new Row("identity_constraint", true, true, true, true)), actual,
                "matrix row = (category, digestChanged, elesoraCanonicalChanged, "
                        + "identityChanged, allNamespaceChanged)");
    }

    @Test
    void whitespaceChangesDigestAndFingerprintWithoutChangingSemantics() throws Exception {
        long baseDigest = resourceDigest(base());
        String baseElesora = signature(base(), key -> "elesora".equals(key.getNamespace()));
        long whitespaceDigest = resourceDigest(whitespaceVariant());
        assertNotEquals(baseDigest, whitespaceDigest, "whitespace bytes change the raw digest");
        assertEquals(baseElesora,
                signature(whitespaceVariant(), key -> "elesora".equals(key.getNamespace())),
                "whitespace keeps the canonical Json semantics");
        long baseFingerprint = composedFingerprint(SEED, baseDigest, edges(), SALT);
        long whitespaceFingerprint = composedFingerprint(SEED, whitespaceDigest, edges(), SALT);
        assertNotEquals(baseFingerprint, whitespaceFingerprint,
                "whitespace propagates through contentHash even though semantics are unchanged");
    }

    @Test
    void fingerprintInputsAreSeedContentGraphAndSalt() throws Exception {
        long content = resourceDigest(base());
        long baseline = composedFingerprint(SEED, content, edges(), SALT);
        assertEquals(baseline, composedFingerprint(SEED, content, edges(), SALT),
                "identical inputs must produce an identical fingerprint");
        assertNotEquals(baseline, composedFingerprint(SEED + 1, content, edges(), SALT),
                "seed is a fingerprint input");
        assertNotEquals(baseline, composedFingerprint(SEED, content + 1, edges(), SALT),
                "RulesReloadListener.contentHash is a fingerprint input");
        assertNotEquals(baseline, composedFingerprint(SEED, content,
                edges("minecraft:gold_ingot", "minecraft:iron_ingot", 1), SALT),
                "RecipeGraph.fingerprint is a fingerprint input");
        assertNotEquals(baseline, composedFingerprint(SEED, content, edges(), SALT + 1),
                "configSalt is a fingerprint input");
    }

    @Test
    void recipeGraphFingerprintIsOrderAndWitnessSensitive() throws Exception {
        edgesField().set(null, edges());
        long baseline = RecipeGraph.fingerprint();
        edgesField().set(null, edges());
        assertEquals(baseline, RecipeGraph.fingerprint(),
                "identical recipe graphs must produce an identical fingerprint");

        edgesField().set(null, reorderedEdges());
        assertNotEquals(baseline, RecipeGraph.fingerprint(),
                "the same edges in a different insertion order change the recipe graph digest");
        edgesField().set(null, edges("minecraft:gold_ingot", "minecraft:iron_ingot", 1));
        assertNotEquals(baseline, RecipeGraph.fingerprint(),
                "candidate id is a recipe graph fingerprint input");
        edgesField().set(null, edges("minecraft:iron_ingot", "minecraft:gold_ingot", 1));
        assertNotEquals(baseline, RecipeGraph.fingerprint(),
                "witness is a recipe graph fingerprint input");
        edgesField().set(null, edges("minecraft:iron_ingot", "minecraft:iron_ingot", 2));
        assertNotEquals(baseline, RecipeGraph.fingerprint(),
                "output count is a recipe graph fingerprint input");
    }
}
