package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.AxisMap;
import com.agsl.elesora.binding.FieldSpec;
import com.agsl.elesora.binding.NumberProvider;
import com.agsl.elesora.binding.PredicateSpecs;
import com.agsl.elesora.binding.Predicates;
import com.agsl.elesora.binding.VolumeRules;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.rules.RuleResources;
import com.agsl.elesora.rules.RulesReloadListener;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorRuleSourceSwitchTest {

    static final class MemResources implements ResourceManager {
        private final LinkedHashMap<ResourceLocation, List<Resource>> stacks;

        MemResources(Map<ResourceLocation, List<Resource>> stacks) {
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
                return true;
            }
            String value = id.getPath();
            return value.equals(path) || value.startsWith(path + "/");
        }
    }

    static Resource res(String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return new Resource(null, () -> new ByteArrayInputStream(bytes));
    }

    static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    static Map<ResourceLocation, List<Resource>> stacks() {
        return new LinkedHashMap<>();
    }

    static void put(Map<ResourceLocation, List<Resource>> stacks, String path, String... bodies) {
        List<Resource> stack = new ArrayList<>();
        for (String body : bodies) {
            stack.add(res(body));
        }
        stacks.put(id("elesora:" + path), List.copyOf(stack));
    }

    static Path dataPath(String relative) throws Exception {
        URL url = RefactorRuleSourceSwitchTest.class.getClassLoader()
                .getResource("data/elesora/" + relative);
        assertNotNull(url, "repo data missing: " + relative);
        return Path.of(url.toURI());
    }

    static Map<ResourceLocation, List<Resource>> repoStacks(String relative) throws Exception {
        Map<ResourceLocation, List<Resource>> out = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(dataPath(relative))) {
            for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing(Path::toString)).toList()) {
                String name = file.getFileName().toString();
                String path = relative + "/" + name;
                out.put(id("elesora:" + path),
                        List.of(res(Files.readString(file, StandardCharsets.UTF_8))));
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    static <T> T invoke(String name, Class<?>[] types, Object... args) {
        try {
            Method method = RulesReloadListener.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return (T) method.invoke(null, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error failure) {
                throw failure;
            }
            throw new AssertionError(cause);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    static JsonElement read(Resource resource) throws Exception {
        try (InputStream stream = resource.open()) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
    }

    static String legacySimpleName(ResourceLocation file, String registry) {
        String path = file.getPath();
        String prefix = registry + "/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        return tail.isEmpty() ? null : tail;
    }

    static double legacyNumber(JsonObject json, String key, double fallback) {
        return json.has(key) ? json.get(key).getAsDouble() : fallback;
    }

    static Map<ResourceLocation, JsonElement> legacyTree(ResourceManager manager, String directory) {
        Map<ResourceLocation, JsonElement> result = new java.util.TreeMap<>();
        manager.listResourceStacks(directory, path -> path.getPath().endsWith(".json"))
                .forEach((file, stack) -> {
                    if (stack.isEmpty()) {
                        return;
                    }
                    try {
                        result.put(file, read(stack.getLast()));
                    } catch (Exception ignored) {
                    }
                });
        return result;
    }

    static Map<ResourceLocation, JsonElement> legacyProviders(ResourceManager manager, String directory,
                                                              String idPrefix) {
        Map<ResourceLocation, JsonElement> result = new HashMap<>();
        manager.listResourceStacks(directory, path -> path.getPath().endsWith(".json"))
                .forEach((file, stack) -> {
                    if (stack.isEmpty()) {
                        return;
                    }
                    String path = file.getPath();
                    if (!path.endsWith(".json")) {
                        return;
                    }
                    ResourceLocation key = ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                            idPrefix + "/" + path.substring(directory.length() + 1,
                                    path.length() - ".json".length()));
                    try {
                        result.put(key, read(stack.getLast()));
                    } catch (Exception ignored) {
                    }
                });
        return result;
    }

    static Map<ResourceLocation, JsonElement> legacyPredicates(ResourceManager manager) {
        Map<ResourceLocation, JsonElement> result = new LinkedHashMap<>();
        Map<ResourceLocation, List<Resource>> files = new LinkedHashMap<>(
                manager.listResourceStacks("preds", path -> path.getPath().endsWith(".json")));
        List<ResourceLocation> ids = new ArrayList<>(files.keySet());
        ids.sort(Comparator.comparing(ResourceLocation::toString));
        for (ResourceLocation file : ids) {
            List<Resource> stack = files.get(file);
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            String path = file.getPath();
            String trimmed = path.substring("preds/".length(), path.length() - ".json".length());
            ResourceLocation key = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), trimmed);
            try {
                JsonElement json = read(stack.getLast());
                if (json == null || json.isJsonNull() || (!json.isJsonObject() && !json.isJsonArray())) {
                    continue;
                }
                result.put(key, json);
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    static AxisMap legacyAxes(ResourceManager manager) {
        Map<String, Map<String, Double>> axes = new LinkedHashMap<>();
        double[] mdl = {0.1};
        manager.listResourceStacks("binding/axis", path -> path.getPath().endsWith(".json"))
                .forEach((file, stack) -> {
                    if (stack.isEmpty()) {
                        return;
                    }
                    try {
                        JsonObject json = read(stack.getLast()).getAsJsonObject();
                        if (json.has("mdl_per_atom")) {
                            mdl[0] = json.get("mdl_per_atom").getAsDouble();
                            return;
                        }
                        String key = json.has("id") ? json.get("id").getAsString()
                                : legacySimpleName(file, "binding/axis");
                        Map<String, Double> weights = new LinkedHashMap<>();
                        JsonElement element = json.get("weights");
                        if (element != null && element.isJsonObject()) {
                            for (Map.Entry<String, JsonElement> weight : element.getAsJsonObject().entrySet()) {
                                weights.put(weight.getKey(), weight.getValue().getAsDouble());
                            }
                        }
                        if (key != null) {
                            axes.put(key, Map.copyOf(weights));
                        }
                    } catch (Exception ignored) {
                    }
                });
        return new AxisMap(Map.copyOf(axes), mdl[0]);
    }

    static VolumeRules legacyVolumes(ResourceManager manager) {
        double[] fallback = {1.0};
        Map<String, Double> tags = new LinkedHashMap<>();
        manager.listResourceStacks("binding/volume", path -> path.getPath().endsWith(".json"))
                .forEach((file, stack) -> {
                    if (stack.isEmpty()) {
                        return;
                    }
                    try {
                        JsonObject json = read(stack.getLast()).getAsJsonObject();
                        String name = legacySimpleName(file, "binding/volume");
                        if ("default".equals(name) && !json.has("tag") && !json.has("id")) {
                            fallback[0] = legacyNumber(json, "value", legacyNumber(json, "default", 1.0));
                            return;
                        }
                        String tag = json.has("tag") ? json.get("tag").getAsString()
                                : json.has("id") ? json.get("id").getAsString() : "#" + name;
                        double volume = legacyNumber(json, "volume", legacyNumber(json, "value", fallback[0]));
                        tags.put(tag, volume);
                    } catch (Exception ignored) {
                    }
                });
        return new VolumeRules(fallback[0], Map.copyOf(tags));
    }

    static <T> T legacyLoad(ResourceManager manager, String path, Codec<T> codec, T fallback) {
        ResourceLocation key = ResourceLocation.parse("elesora:" + path);
        try {
            if (manager.getResource(key).isEmpty()) {
                return fallback;
            }
            try (InputStream stream = manager.getResource(key).get().open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                return codec.parse(JsonOps.INSTANCE, json).result().orElse(fallback);
            }
        } catch (Exception error) {
            return fallback;
        }
    }

    static <T> T legacyLoadRequired(ResourceManager manager, String path, Codec<T> codec) {
        ResourceLocation key = ResourceLocation.parse("elesora:" + path);
        try {
            if (manager.getResource(key).isEmpty()) {
                throw new IllegalStateException("Missing required rules: " + key);
            }
            try (InputStream stream = manager.getResource(key).get().open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                return codec.parse(JsonOps.INSTANCE, json).result()
                        .orElseThrow(() -> new IllegalStateException("Failed to parse required rules: " + key));
            }
        } catch (IllegalStateException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("Failed to load required rules: " + key, error);
        }
    }

    static FormRules legacyForms(ResourceManager manager) {
        ResourceLocation key = ResourceLocation.parse("elesora:rules/forms.json");
        try {
            if (manager.getResource(key).isEmpty()) {
                return FormRules.EMPTY;
            }
            try (InputStream stream = manager.getResource(key).get().open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                return FormRules.load(json, message -> {
                });
            }
        } catch (Exception error) {
            return FormRules.EMPTY;
        }
    }

    static Map<ResourceLocation, JsonElement> raw(Map<ResourceLocation, NumberProvider> providers) {
        Map<ResourceLocation, JsonElement> out = new LinkedHashMap<>();
        providers.forEach((key, provider) -> out.put(key, provider.raw()));
        return out;
    }

    @Test
    void predsSwitchKeepsSelectionKeysAndResolvesWaterReference() throws Exception {
        String water = Files.readString(dataPath("preds/water_not_flammable.json"), StandardCharsets.UTF_8);
        Map<ResourceLocation, List<Resource>> source = stacks();
        put(source, "preds/water_not_flammable.json", water);
        put(source, "preds/override_probe.json",
                "{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:dirt\"}",
                "{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}");
        put(source, "preds/malformed.json", "3");
        MemResources manager = new MemResources(source);

        Map<ResourceLocation, JsonElement> expected = legacyPredicates(manager);
        Map<ResourceLocation, JsonElement> actual = invoke("loadPredicates",
                new Class<?>[]{ResourceManager.class}, manager);

        assertEquals(expected, actual, "preds 切换前后选中资源或逻辑键不一致");
        assertNotNull(actual.get(id("elesora:water_not_flammable")));
        assertEquals("minecraft:stone", actual.get(id("elesora:override_probe"))
                .getAsJsonObject().get("id").getAsString());
        assertFalse(actual.containsKey(id("elesora:malformed")));
        assertFalse(actual.containsKey(id("elesora:absent")));

        Map<ResourceLocation, JsonElement> saved = PredicateSpecs.all();
        try {
            PredicateSpecs.set(actual);
            assertNotNull(PredicateSpecs.get("elesora:water_not_flammable"));
            JsonObject reference = new JsonObject();
            reference.addProperty("condition", "minecraft:reference");
            reference.addProperty("name", "elesora:water_not_flammable");
            Method flatten = Predicates.class.getDeclaredMethod("flatten", JsonElement.class, int.class);
            flatten.setAccessible(true);
            JsonElement resolved = (JsonElement) flatten.invoke(null, reference, 0);
            assertNotNull(resolved, "water_not_flammable 的 reference 未解析到 preds 内容");
            assertEquals("minecraft:all_of", resolved.getAsJsonObject().get("condition").getAsString());
            assertEquals(2, resolved.getAsJsonObject().getAsJsonArray("terms").size());
        } finally {
            PredicateSpecs.set(saved);
        }
    }

    @Test
    void singletonSwitchKeepsDefaultsNestedParseAndMissingBehavior() throws Exception {
        Map<ResourceLocation, List<Resource>> source = stacks();
        put(source, "rules/sample.json", "{\"a\":\"b\"}");
        put(source, "rules/nested.json", "{\"outer\":{\"k\":\"v\"}}");
        put(source, "rules/bad.json", "{broken");
        put(source, "rules/wrongshape.json", "[]");
        MemResources manager = new MemResources(source);

        Codec<Map<String, String>> codec = Codec.unboundedMap(Codec.STRING, Codec.STRING);
        Map<String, String> fallback = Map.of("fb", "1");
        for (String path : List.of("rules/sample.json", "rules/absent.json", "rules/bad.json",
                "rules/wrongshape.json")) {
            assertEquals(legacyLoad(manager, path, codec, fallback),
                    invoke("load", new Class<?>[]{ResourceManager.class, String.class, Codec.class, Object.class},
                            manager, path, codec, fallback), "单例 " + path + " 切换前后不一致");
        }
        assertEquals(Map.of("a", "b"), invoke("load",
                new Class<?>[]{ResourceManager.class, String.class, Codec.class, Object.class},
                manager, "rules/sample.json", codec, fallback));
        assertEquals(fallback, invoke("load",
                new Class<?>[]{ResourceManager.class, String.class, Codec.class, Object.class},
                manager, "rules/absent.json", codec, fallback));

        Codec<Map<String, Map<String, String>>> nested =
                Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.STRING));
        Map<String, Map<String, String>> nestedFallback = Map.of();
        assertEquals(legacyLoad(manager, "rules/nested.json", nested, nestedFallback),
                invoke("load", new Class<?>[]{ResourceManager.class, String.class, Codec.class, Object.class},
                        manager, "rules/nested.json", nested, nestedFallback), "单例嵌套解析不一致");

        assertEquals(legacyLoadRequired(manager, "rules/sample.json", codec),
                invoke("loadRequired", new Class<?>[]{ResourceManager.class, String.class, Codec.class},
                        manager, "rules/sample.json", codec));
        assertThrows(IllegalStateException.class,
                () -> legacyLoadRequired(manager, "rules/absent.json", codec));
        assertThrows(IllegalStateException.class,
                () -> invoke("loadRequired", new Class<?>[]{ResourceManager.class, String.class, Codec.class},
                        manager, "rules/absent.json", codec));

        Map<ResourceLocation, List<Resource>> formSource = stacks();
        put(formSource, "rules/forms.json",
                "{\"forms\":[{\"id\":\"elesora:probe\",\"placement\":\"item\","
                        + "\"when\":{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}}]}");
        MemResources formManager = new MemResources(formSource);
        FormRules expectedForms = legacyForms(formManager);
        FormRules actualForms = invoke("loadForms", new Class<?>[]{ResourceManager.class}, formManager);
        assertEquals(expectedForms.rules().size(), actualForms.rules().size());
        assertEquals(expectedForms.rules().getFirst().id(), actualForms.rules().getFirst().id());
        FormRules missingForms = invoke("loadForms", new Class<?>[]{ResourceManager.class},
                new MemResources(stacks()));
        assertEquals(0, missingForms.size());

        assertEquals(Optional.empty(), RuleResources.get(new MemResources(stacks()),
                id("elesora:rules/absent.json")));
        assertTrue(RuleResources.get(formManager, id("elesora:rules/forms.json")).isPresent());
    }

    @Test
    void valueAndCountSwitchPreservesLogicalKeysAndNestedProviders() throws Exception {
        Map<ResourceLocation, List<Resource>> source = new LinkedHashMap<>();
        source.putAll(repoStacks("binding/value"));
        source.putAll(repoStacks("binding/count"));
        put(source, "binding/value/nested_probe.json", "{\"type\":\"constant\",\"value\":1.25}");
        put(source, "binding/value/override_probe.json", "1.0", "2.0");
        put(source, "binding/count/nested_probe.json", "{\"type\":\"constant\",\"value\":7}");
        put(source, "binding/count/bad.json", "{broken");
        MemResources manager = new MemResources(source);

        Map<ResourceLocation, JsonElement> expectedValues =
                legacyProviders(manager, "binding/value", "values");
        Map<ResourceLocation, JsonElement> expectedCounts =
                legacyProviders(manager, "binding/count", "counts");
        Map<ResourceLocation, NumberProvider> values = invoke("loadProviders",
                new Class<?>[]{ResourceManager.class, String.class, String.class},
                manager, "binding/value", "values");
        Map<ResourceLocation, NumberProvider> counts = invoke("loadProviders",
                new Class<?>[]{ResourceManager.class, String.class, String.class},
                manager, "binding/count", "counts");

        assertEquals(expectedValues, raw(values), "binding/value→values 逻辑键或选中资源不一致");
        assertEquals(expectedCounts, raw(counts), "binding/count→counts 逻辑键或选中资源不一致");
        assertTrue(values.containsKey(id("elesora:values/repair_bonus")));
        assertTrue(counts.containsKey(id("elesora:counts/atoms_max")));
        assertFalse(counts.containsKey(id("elesora:counts/bad")));
        ResourceLocation context = id("elesora:probe");
        assertEquals(1.25, values.get(id("elesora:values/nested_probe")).resolve(context, "salt"), 1e-9);
        assertEquals(7.0, counts.get(id("elesora:counts/nested_probe")).resolve(context, "salt"), 1e-9);
        assertEquals(2.0, values.get(id("elesora:values/override_probe")).resolve(context, "salt"), 1e-9);
    }

    @Test
    void axisAndVolumeSwitchPreservesDefaultsAndSelectedResource() throws Exception {
        Map<ResourceLocation, List<Resource>> source = new LinkedHashMap<>();
        source.putAll(repoStacks("binding/axis"));
        source.putAll(repoStacks("binding/volume"));
        put(source, "binding/axis/override_probe.json",
                "{\"id\":\"a\",\"weights\":{\"x\":1.0}}",
                "{\"id\":\"b\",\"weights\":{\"x\":2.0}}");
        put(source, "binding/volume/override_probe.json",
                "{\"tag\":\"#a\",\"volume\":1.0}", "{\"tag\":\"#b\",\"volume\":5.0}");
        put(source, "binding/volume/bad.json", "{broken");
        MemResources manager = new MemResources(source);

        assertEquals(legacyAxes(manager), invoke("loadAxes",
                new Class<?>[]{ResourceManager.class}, manager), "axis 切换前后不一致");
        assertEquals(legacyVolumes(manager), invoke("loadVolumes",
                new Class<?>[]{ResourceManager.class}, manager), "volume 切换前后不一致");

        AxisMap axes = invoke("loadAxes", new Class<?>[]{ResourceManager.class}, manager);
        VolumeRules volumes = invoke("loadVolumes", new Class<?>[]{ResourceManager.class}, manager);
        assertEquals(0.12, axes.mdlPerAtom(), 1e-9);
        assertEquals(2.0, axes.axes().get("b").get("x"), 1e-9);
        assertFalse(axes.axes().containsKey("a"));
        assertEquals(5.0, volumes.tags().get("#b"), 1e-9);
        assertEquals(0.1, volumes.fallback(), 1e-9);

        Map<ResourceLocation, List<Resource>> sparse = stacks();
        put(sparse, "binding/volume/only.json", "{\"tag\":\"#x\",\"volume\":3.0}");
        assertEquals(1.0, ((VolumeRules) invoke("loadVolumes",
                new Class<?>[]{ResourceManager.class}, new MemResources(sparse))).fallback(), 1e-9);
        assertEquals(0.1, ((AxisMap) invoke("loadAxes",
                new Class<?>[]{ResourceManager.class}, new MemResources(stacks()))).mdlPerAtom(), 1e-9);
    }

    @SuppressWarnings("unchecked")
    @Test
    void fieldTreeSwitchPreservesSelectionAndDecode() throws Exception {
        Map<ResourceLocation, List<Resource>> source = new LinkedHashMap<>();
        source.putAll(repoStacks("binding/field"));
        put(source, "binding/field/override_probe.json",
                "{\"id\":\"elesora:f_low\",\"dimension\":\"minecraft:overworld\"}",
                "{\"id\":\"elesora:f_high\",\"dimension\":\"minecraft:nether\"}");
        put(source, "binding/field/bad.json", "{broken");
        MemResources manager = new MemResources(source);

        Map<ResourceLocation, JsonElement> expected = legacyTree(manager, "binding");
        Map<ResourceLocation, JsonElement> actual = invoke("loadTree",
                new Class<?>[]{ResourceManager.class, String.class}, manager, "binding");
        assertEquals(expected, actual, "binding tree 切换前后不一致");
        assertNotNull(actual.get(id("elesora:binding/field/overworld.json")));
        assertEquals("elesora:f_high", actual.get(id("elesora:binding/field/override_probe.json"))
                .getAsJsonObject().get("id").getAsString());
        assertFalse(actual.containsKey(id("elesora:binding/field/bad.json")));

        Function<JsonElement, DataResult<FieldSpec>> decoder = FieldSpec::decode;
        List<FieldSpec> decoded = invoke("decodeAll",
                new Class<?>[]{Map.class, String.class, Function.class}, actual, "field", decoder);
        assertEquals(4, decoded.size());
        assertTrue(decoded.stream().anyMatch(spec -> spec.id().equals(id("elesora:f_high"))));
    }
}
