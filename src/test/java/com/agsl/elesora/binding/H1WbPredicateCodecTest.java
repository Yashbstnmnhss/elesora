package com.agsl.elesora.binding;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.form.PropertyPredicate;
import com.agsl.elesora.content.PredicateConditions;
import com.agsl.elesora.rules.RulesReloadListener;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbPredicateCodecTest {
    private static final ResourceLocation STONE = ResourceLocation.parse("minecraft:stone");
    private static final ResourceLocation DIAMOND = ResourceLocation.parse("minecraft:diamond");

    private Map<ResourceLocation, JsonElement> saved;

    @BeforeEach
    void remember() {
        saved = PredicateSpecs.all();
        Predicates.clear();
    }

    @AfterEach
    void restore() {
        PredicateSpecs.set(saved);
        Predicates.clear();
    }

    @Test
    void nestedCombinatorsAndArrayFlattenThroughRealLoader() {
        JsonElement input = json("""
                {
                  "condition": "all_of",
                  "terms": [
                    {"condition": "elesora:item_id", "id": "minecraft:stone"},
                    {"condition": "any_of", "terms": [
                      {"condition": "elesora:lacks_tag", "tag": "minecraft:volatile"},
                      {"condition": "elesora:block_item"}
                    ]},
                    {"condition": "elesora:not", "term": {
                      "condition": "elesora:target_tag", "tag": "minecraft:logs"
                    }},
                    {"condition": "elesora:match_block", "blocks": ["minecraft:stone"]}
                  ]
                }
                """);
        JsonElement flattened = flatten(input);
        assertNotNull(flattened);
        JsonObject root = flattened.getAsJsonObject();
        assertEquals("minecraft:all_of", root.get("condition").getAsString());
        var terms = root.getAsJsonArray("terms");
        assertEquals(4, terms.size());
        assertEquals("elesora:item_id", terms.get(0).getAsJsonObject().get("condition").getAsString());
        assertEquals("minecraft:stone", terms.get(0).getAsJsonObject().get("id").getAsString());

        JsonObject anyOf = terms.get(1).getAsJsonObject();
        assertEquals("minecraft:any_of", anyOf.get("condition").getAsString());
        assertEquals(2, anyOf.getAsJsonArray("terms").size());
        assertEquals("elesora:lacks_tag",
                anyOf.getAsJsonArray("terms").get(0).getAsJsonObject().get("condition").getAsString());
        assertEquals("elesora:block_item",
                anyOf.getAsJsonArray("terms").get(1).getAsJsonObject().get("condition").getAsString());

        JsonObject inverted = terms.get(2).getAsJsonObject();
        assertEquals("minecraft:inverted", inverted.get("condition").getAsString());
        JsonObject inner = inverted.getAsJsonObject("term");
        assertEquals("elesora:target_tag", inner.get("condition").getAsString());
        assertEquals("minecraft:logs", inner.get("tag").getAsString());

        JsonObject matchBlock = terms.get(3).getAsJsonObject();
        assertEquals("elesora:match_block", matchBlock.get("condition").getAsString());
        assertEquals("minecraft:stone", matchBlock.getAsJsonArray("blocks").get(0).getAsString());

        JsonElement array = flatten(json("[{\"condition\":\"elesora:block_item\"}]"));
        assertNotNull(array);
        assertEquals("minecraft:all_of", array.getAsJsonObject().get("condition").getAsString());
        assertEquals(1, array.getAsJsonObject().getAsJsonArray("terms").size());
        assertEquals("elesora:block_item",
                array.getAsJsonObject().getAsJsonArray("terms").get(0).getAsJsonObject()
                        .get("condition").getAsString());

        JsonElement aliases = flatten(json("""
                {"condition": "elesora:not", "term": {"condition": "elesora:item_id", "id": "minecraft:stone"}}
                """));
        assertNotNull(aliases);
        assertEquals("minecraft:inverted", aliases.getAsJsonObject().get("condition").getAsString());
        JsonElement allAlias = flatten(json("""
                {"condition": "elesora:all_of", "terms": [{"condition": "elesora:block_item"}]}
                """));
        assertNotNull(allAlias);
        assertEquals("minecraft:all_of", allAlias.getAsJsonObject().get("condition").getAsString());
        JsonElement anyAlias = flatten(json("""
                {"condition": "elesora:any_of", "terms": [{"condition": "elesora:block_item"}]}
                """));
        assertNotNull(anyAlias);
        assertEquals("minecraft:any_of", anyAlias.getAsJsonObject().get("condition").getAsString());
    }

    @Test
    void referencesResolveNestedPredsThroughRealLoader() {
        Map<ResourceLocation, JsonElement> specs = new LinkedHashMap<>();
        specs.put(id("elesora:probe_leaf"),
                json("{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}"));
        specs.put(id("elesora:probe_mid"), reference("elesora:reference", "elesora:probe_leaf"));
        specs.put(id("elesora:probe_root"), json("""
                {"condition": "any_of", "terms": [
                  {"condition": "elesora:reference", "name": "elesora:probe_mid"},
                  {"condition": "elesora:lacks_tag", "tag": "#minecraft:volatile"}
                ]}
                """));
        PredicateSpecs.set(specs);

        JsonElement resolved = flatten(reference("minecraft:reference", "elesora:probe_root"));
        assertNotNull(resolved);
        JsonObject root = resolved.getAsJsonObject();
        assertEquals("minecraft:any_of", root.get("condition").getAsString());
        JsonObject first = root.getAsJsonArray("terms").get(0).getAsJsonObject();
        assertEquals("elesora:item_id", first.get("condition").getAsString());
        assertEquals("minecraft:stone", first.get("id").getAsString());
        JsonObject second = root.getAsJsonArray("terms").get(1).getAsJsonObject();
        assertEquals("elesora:lacks_tag", second.get("condition").getAsString());
        assertEquals("#minecraft:volatile", second.get("tag").getAsString());

        JsonElement viaElesora = flatten(reference("elesora:reference", "elesora:probe_root"));
        assertEquals(resolved, viaElesora);
    }

    @Test
    void missingReferenceAndEmptyNameWarnWithName() {
        PredicateSpecs.set(Map.of());
        try (Capture capture = new Capture()) {
            assertFalse(Predicates.test(reference("elesora:reference", "elesora:absent_probe"), STONE));
            assertTrue(capture.warned(
                    "predicate reference 'elesora:absent_probe' not found under data/elesora/preds"));
            assertFalse(Predicates.test(reference("minecraft:reference", "elesora:other_absent"), DIAMOND));
            assertTrue(capture.warned(
                    "predicate reference 'elesora:other_absent' not found under data/elesora/preds"));
            assertFalse(Predicates.test(reference("elesora:reference", ""), STONE));
            assertTrue(capture.warned("predicate reference '' not found under data/elesora/preds"));
        }
    }

    @Test
    void referenceCycleStopsAtDepthLimitWithGenericWarning() {
        Map<ResourceLocation, JsonElement> specs = new LinkedHashMap<>();
        specs.put(id("elesora:cycle_a"), reference("elesora:reference", "elesora:cycle_b"));
        specs.put(id("elesora:cycle_b"), reference("minecraft:reference", "elesora:cycle_a"));
        specs.put(id("elesora:self_cycle"), reference("elesora:reference", "elesora:self_cycle"));
        PredicateSpecs.set(specs);

        try (Capture capture = new Capture()) {
            assertFalse(Predicates.test(reference("elesora:reference", "elesora:cycle_a"), STONE));
            assertTrue(capture.warned("predicate nesting deeper than 16"));
            assertFalse(capture.lines().stream().anyMatch(line -> line.contains("elesora:cycle_")));
            assertFalse(Predicates.test(reference("elesora:reference", "elesora:self_cycle"), STONE));
            assertTrue(capture.lines().stream()
                    .filter(line -> line.contains("predicate nesting deeper than 16")).count() >= 2);
        }
    }

    @Test
    void unsupportedConditionAndMalformedLeafWarnWithInput() {
        try (Capture capture = new Capture()) {
            JsonElement unsupported = json("{\"condition\":\"elesora:has_tag\",\"tag\":\"x\"}");
            assertNull(flatten(unsupported));
            assertFalse(Predicates.test(unsupported, STONE));
            assertTrue(capture.warned("unsupported predicate condition 'elesora:has_tag'"));
            assertFalse(Predicates.test(json("3"), STONE));
            assertTrue(capture.warned("predicate must be an object or array: 3"));
        }
    }

    @Test
    void loaderWarnsWithFileIdForBadPredicateFiles() {
        Map<ResourceLocation, List<Resource>> stacks = new LinkedHashMap<>();
        put(stacks, "preds/good.json",
                "{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}");
        put(stacks, "preds/bad_scalar.json", "3");
        put(stacks, "preds/bad_json.json", "{broken");
        try (Capture capture = new Capture()) {
            Map<ResourceLocation, JsonElement> loaded = loadPredicates(new MemResources(stacks));
            assertTrue(loaded.containsKey(id("elesora:good")));
            assertFalse(loaded.containsKey(id("elesora:bad_scalar")));
            assertFalse(loaded.containsKey(id("elesora:bad_json")));
            assertTrue(capture.warned("predicate elesora:bad_scalar: expected object or array"));
            assertTrue(capture.warned("predicate elesora:bad_json:"));
        }
    }

    @Test
    void missingReferenceAndCycleLoadWithoutWarningAndFailLazily() {
        Map<ResourceLocation, List<Resource>> stacks = new LinkedHashMap<>();
        put(stacks, "preds/missing_ref.json",
                "{\"condition\":\"elesora:reference\",\"name\":\"elesora:absent_probe\"}");
        put(stacks, "preds/cycle_a.json",
                "{\"condition\":\"elesora:reference\",\"name\":\"elesora:cycle_b\"}");
        put(stacks, "preds/cycle_b.json",
                "{\"condition\":\"elesora:reference\",\"name\":\"elesora:cycle_a\"}");
        try (Capture capture = new Capture()) {
            Map<ResourceLocation, JsonElement> loaded = loadPredicates(new MemResources(stacks));
            assertTrue(loaded.containsKey(id("elesora:missing_ref")));
            assertTrue(loaded.containsKey(id("elesora:cycle_a")));
            assertTrue(loaded.containsKey(id("elesora:cycle_b")));
            assertTrue(capture.lines().stream()
                    .noneMatch(line -> line.contains("predicate reference")
                            || line.contains("predicate nesting")));
            PredicateSpecs.set(loaded);
            assertFalse(Predicates.test(loaded.get(id("elesora:missing_ref")), STONE));
            assertTrue(capture.warned(
                    "predicate reference 'elesora:absent_probe' not found under data/elesora/preds"));
            assertFalse(Predicates.test(loaded.get(id("elesora:cycle_a")), STONE));
            assertTrue(capture.warned("predicate nesting deeper than 16"));
        }
    }

    @Test
    void invertedAliasesAreAcceptedButNotRemappedForTheCodec() {
        for (String condition : new String[]{"elesora:inverted", "inverted"}) {
            assertTrue(BindingPrimitives.isSupportedCondition(condition));
            JsonObject input = new JsonObject();
            input.addProperty("condition", condition);
            input.add("term", json("{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}"));
            JsonElement flat = flatten(input);
            assertNotNull(flat);
            assertEquals(condition, flat.getAsJsonObject().get("condition").getAsString());
        }
    }

    @Test
    void extensionLeafCodecsDecodeValidShapesAndRejectMissingFields() {
        PredicateConditions.ItemIdCondition itemId = PredicateConditions.ItemIdCondition.CODEC
                .codec().parse(JsonOps.INSTANCE, json("{\"id\":\"minecraft:stone\"}")).getOrThrow();
        assertEquals(STONE, itemId.id());
        var missingItem = PredicateConditions.ItemIdCondition.CODEC
                .codec().parse(JsonOps.INSTANCE, json("{}"));
        assertTrue(missingItem.error().isPresent());
        assertTrue(missingItem.error().get().message().contains("id"));
        var badItem = PredicateConditions.ItemIdCondition.CODEC
                .codec().parse(JsonOps.INSTANCE, json("{\"id\":5}"));
        assertTrue(badItem.error().isPresent());

        assertNotNull(PredicateConditions.BlockItemCondition.CODEC
                .codec().parse(JsonOps.INSTANCE, json("{}")).getOrThrow());
    }

    @Test
    void propertyPredicateResolvesReferenceAndDocumentsMissingValidation() {
        Map<ResourceLocation, JsonElement> specs = new LinkedHashMap<>();
        specs.put(id("elesora:pp_probe"), json("""
                {"condition":"elesora:material_property","property":"cohesion","min":1.0}
                """));
        specs.put(id("elesora:pp_ref"), reference("reference", "elesora:pp_probe"));
        specs.put(id("elesora:pp_cycle_a"), reference("reference", "elesora:pp_cycle_b"));
        specs.put(id("elesora:pp_cycle_b"), reference("reference", "elesora:pp_cycle_a"));
        PredicateSpecs.set(specs);

        assertTrue(PropertyPredicate.test(reference("reference", "elesora:pp_ref"),
                Map.of("cohesion", 1.5)));
        assertFalse(PropertyPredicate.test(reference("reference", "elesora:pp_ref"),
                Map.of("cohesion", 0.5)));
        assertFalse(PropertyPredicate.test(reference("reference", "elesora:absent_pp"),
                Map.of("cohesion", 1.5)));
        assertFalse(PropertyPredicate.test(reference("reference", "elesora:pp_cycle_a"),
                Map.of("cohesion", 1.5)));

        List<String> warnings = new ArrayList<>();
        assertFalse(PropertyPredicate.validate(reference("reference", ""), warnings::add));
        assertTrue(warnings.get(0).contains("requires reference needs a name"));
        List<String> missingWarnings = new ArrayList<>();
        assertTrue(PropertyPredicate.validate(reference("reference", "elesora:absent_pp"),
                missingWarnings::add));
        assertTrue(missingWarnings.isEmpty());
        List<String> cycleWarnings = new ArrayList<>();
        assertTrue(PropertyPredicate.validate(reference("reference", "elesora:pp_cycle_a"),
                cycleWarnings::add));
        assertTrue(cycleWarnings.isEmpty());
    }

    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    private static ResourceLocation id(String text) {
        return ResourceLocation.parse(text);
    }

    private static JsonObject reference(String condition, String name) {
        JsonObject object = new JsonObject();
        object.addProperty("condition", condition);
        object.addProperty("name", name);
        return object;
    }

    private static JsonElement flatten(JsonElement element) {
        try {
            Method method = Predicates.class.getDeclaredMethod("flatten", JsonElement.class, int.class);
            method.setAccessible(true);
            return (JsonElement) method.invoke(null, element, 0);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, JsonElement> loadPredicates(ResourceManager manager) {
        try {
            Method method = RulesReloadListener.class.getDeclaredMethod(
                    "loadPredicates", ResourceManager.class);
            method.setAccessible(true);
            return (Map<ResourceLocation, JsonElement>) method.invoke(null, manager);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void put(Map<ResourceLocation, List<Resource>> stacks, String path, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        stacks.put(id("elesora:" + path),
                List.of(new Resource(null, () -> new ByteArrayInputStream(bytes))));
    }

    private static final class MemResources implements ResourceManager {
        private final LinkedHashMap<ResourceLocation, List<Resource>> stacks;

        private MemResources(Map<ResourceLocation, List<Resource>> stacks) {
            this.stacks = new LinkedHashMap<>(stacks);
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
        public Map<ResourceLocation, Resource> listResources(String path,
                                                             Predicate<ResourceLocation> filter) {
            Map<ResourceLocation, Resource> out = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, List<Resource>> entry : stacks.entrySet()) {
                if (under(entry.getKey(), path) && filter.test(entry.getKey())
                        && !entry.getValue().isEmpty()) {
                    out.put(entry.getKey(), entry.getValue().getLast());
                }
            }
            return out;
        }

        @Override
        public Map<ResourceLocation, List<Resource>> listResourceStacks(
                String path, Predicate<ResourceLocation> filter) {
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
                return true;
            }
            String value = id.getPath();
            return value.equals(path) || value.startsWith(path + "/");
        }
    }

    private static final class CaptureAppender extends AbstractAppender {
        private final List<String> lines = new CopyOnWriteArrayList<>();

        private CaptureAppender() {
            super("h1-wb-c06-capture", null, null, true, new Property[0]);
        }

        @Override
        public void append(LogEvent event) {
            lines.add(event.getLevel().name() + " " + event.getMessage().getFormattedMessage());
        }
    }

    private static final class Capture implements AutoCloseable {
        private final org.apache.logging.log4j.core.Logger logger;
        private final Level previous;
        private final CaptureAppender appender;

        private Capture() {
            logger = (org.apache.logging.log4j.core.Logger) LogManager.getLogger(
                    Elesora.LOGGER.getName());
            previous = logger.getLevel();
            appender = new CaptureAppender();
            appender.start();
            logger.setLevel(Level.ALL);
            logger.addAppender(appender);
        }

        private List<String> lines() {
            return List.copyOf(appender.lines);
        }

        private boolean warned(String fragment) {
            return appender.lines.stream().anyMatch(line -> line.contains(fragment));
        }

        @Override
        public void close() {
            logger.removeAppender(appender);
            appender.stop();
            logger.setLevel(previous);
        }
    }
}
