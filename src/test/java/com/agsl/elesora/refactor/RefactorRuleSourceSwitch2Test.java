package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.*;
import com.agsl.elesora.binding.biology.EnvironmentSpec;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.binding.source.SourceSpec;
import com.agsl.elesora.rules.RuleResources;
import com.agsl.elesora.rules.RulesReloadListener;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorRuleSourceSwitch2Test {
    private static final Path BINDING = Paths.get("src/main/resources/data/elesora/binding");
    private static final Predicate<ResourceLocation> JSON = id -> id.getPath().endsWith(".json");

    private static final List<String> D2 = List.of(
            "observable", "anchor", "projection", "variant", "item", "exception");
    private static final List<String> D3 = List.of(
            "generated", "source", "contribution", "class", "structure", "motif");
    private static final List<String> D4 = List.of(
            "ore", "alloy", "storage", "geo_environment", "environment", "niche", "organ");

    @Test
    void selectedResourcesMatchForEveryBatchDirectory() throws Exception {
        Map<ResourceLocation, List<String>> data = loadRepo();
        addDuplicateContribution(data);
        ResourceManager manager = manager(data);
        for (String directory : concatenate(D2, D3, D4)) {
            Map<ResourceLocation, String> before = new LinkedHashMap<>();
            manager.listResourceStacks(directory, JSON).forEach((id, stack) -> {
                if (!stack.isEmpty()) {
                    before.put(id, read(stack.getLast()));
                }
            });
            Map<ResourceLocation, String> after = new LinkedHashMap<>();
            for (RuleResources.Entry entry : RuleResources.collect(manager, directory, JSON)) {
                after.put(entry.source(), read(entry.resource()));
            }
            assertEquals(before, after, directory);
        }
    }

    @Test
    void batchD2() throws Exception {
        Map<ResourceLocation, List<String>> data = loadRepo();
        ResourceManager manager = manager(data);

        Observables afterObservables = cast(
                invoke("loadObservables", new Class<?>[]{ResourceManager.class}, manager));
        assertEquals(beforeObservables(manager).weights(), afterObservables.weights());

        Map<ResourceLocation, ItemBindingSpec> beforeItems = beforeItems(manager);
        Map<ResourceLocation, ItemBindingSpec> afterItems =
                cast(invoke("loadItems", new Class<?>[]{ResourceManager.class}, manager));
        assertEquals(beforeItems, afterItems);
        assertFalse(afterItems.isEmpty());

        Map<ResourceLocation, JsonElement> beforeTree = beforeTree(manager);
        Map<ResourceLocation, JsonElement> afterTree = cast(invoke("loadTree",
                new Class<?>[]{ResourceManager.class, String.class}, manager, "binding"));
        assertEquals(beforeTree, afterTree);

        assertDecode(beforeTree, afterTree, "anchor", AnchorSpec::decode);
        assertDecode(beforeTree, afterTree, "projection", ProjectionSpec::decode);
        assertDecode(beforeTree, afterTree, "variant", VariantSpec::decode);
        assertDecode(beforeTree, afterTree, "exception", PrimitiveSpec::decode);
    }

    @Test
    void batchD3() throws Exception {
        Map<ResourceLocation, List<String>> data = loadRepo();
        addDuplicateContribution(data);
        ResourceManager manager = manager(data);

        Map<ResourceLocation, JsonElement> beforeTree = beforeTree(manager);
        Map<ResourceLocation, JsonElement> afterTree = cast(invoke("loadTree",
                new Class<?>[]{ResourceManager.class, String.class}, manager, "binding"));
        assertEquals(beforeTree, afterTree);

        assertDecode(beforeTree, afterTree, "generated", GeneratedSpec::decode);
        assertDecode(beforeTree, afterTree, "source", SourceSpec::decode);
        assertDecode(beforeTree, afterTree, "class", ClassSpec::decode);
        assertDecode(beforeTree, afterTree, "structure", StructureSpec::decode);
        assertDecode(beforeTree, afterTree, "motif", MotifSpec::decode);

        List<ContributionSpec> before = localDecodeAll(beforeTree, "contribution", ContributionSpec::decode);
        List<ContributionSpec> after = cast(invoke("decodeAll",
                new Class<?>[]{Map.class, String.class, Function.class},
                afterTree, "contribution", (Function<JsonElement, DataResult<ContributionSpec>>) ContributionSpec::decode));
        assertEquals(before, after);
        assertEquals(1, after.stream().filter(spec -> "elesora:probe".equals(spec.id())).count());
        assertEquals("process", after.stream().filter(spec -> "elesora:probe".equals(spec.id()))
                .findFirst().orElseThrow().mode());
        assertEquals(before.stream().filter(spec -> "elesora:probe".equals(spec.id())).count(), 1);
    }

    @Test
    void batchD4() throws Exception {
        Map<ResourceLocation, List<String>> data = loadRepo();
        ResourceManager manager = manager(data);

        MineralRules afterMinerals = cast(
                invoke("loadMineralRules", new Class<?>[]{ResourceManager.class}, manager));
        assertEquals(beforeMinerals(manager).outputTags(), afterMinerals.outputTags());

        Map<ResourceLocation, JsonElement> beforeTree = beforeTree(manager);
        Map<ResourceLocation, JsonElement> afterTree = cast(invoke("loadTree",
                new Class<?>[]{ResourceManager.class, String.class}, manager, "binding"));
        assertEquals(beforeTree, afterTree);

        assertDecode(beforeTree, afterTree, "alloy", AlloySpec::decode);
        assertDecode(beforeTree, afterTree, "storage", StorageSpec::decode);
        assertDecode(beforeTree, afterTree, "geo_environment", GeoEnvironmentSpec::decode);
        assertDecode(beforeTree, afterTree, "environment", EnvironmentSpec::decode);
        assertDecode(beforeTree, afterTree, "niche",
                json -> NicheSpec.CODEC.parse(JsonOps.INSTANCE, json));
        assertDecode(beforeTree, afterTree, "organ", OrganSpec::decode);
    }

    @Test
    void recipeAndLootKeepIndependentSources() throws Exception {
        Map<ResourceLocation, List<String>> data = loadRepo();
        data.put(ResourceLocation.parse("minecraft:recipe/probe.json"),
                new ArrayList<>(List.of("{\"result\":{\"id\":\"minecraft:iron_ingot\"}}")));
        data.put(ResourceLocation.parse("minecraft:loot_table/entities/probe.json"),
                new ArrayList<>(List.of("{\"pools\":[]}")));
        ResourceManager manager = manager(data);

        Map<ResourceLocation, JsonElement> tree = cast(invoke("loadTree",
                new Class<?>[]{ResourceManager.class, String.class}, manager, "binding"));
        assertTrue(tree.keySet().stream().noneMatch(id ->
                id.getPath().startsWith("recipe/") || id.getPath().startsWith("loot_table/")));
        assertEquals(1, RuleResources.collect(manager, "recipe", JSON).size());
        assertEquals(1, RuleResources.collect(manager, "loot_table", JSON).size());
        assertEquals(1, RuleResources.collect(manager, "loot_table/entities", JSON).size());
    }

    private static <T> void assertDecode(Map<ResourceLocation, JsonElement> beforeTree,
                                         Map<ResourceLocation, JsonElement> afterTree,
                                         String type,
                                         Function<JsonElement, DataResult<T>> decoder) throws Exception {
        List<T> before = localDecodeAll(beforeTree, type, decoder);
        List<T> after = cast(invoke("decodeAll",
                new Class<?>[]{Map.class, String.class, Function.class}, afterTree, type, decoder));
        assertEquals(before, after, type);
        assertFalse(before.isEmpty(), "decoded " + type + " must not be empty");
    }

    private static <T> List<T> localDecodeAll(Map<ResourceLocation, JsonElement> tree, String type,
                                              Function<JsonElement, DataResult<T>> decoder) {
        String prefix = "binding/" + type + "/";
        List<T> result = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : new TreeMap<>(tree).entrySet()) {
            if (!entry.getKey().getPath().startsWith(prefix)) {
                continue;
            }
            decoder.apply(entry.getValue()).result().ifPresent(result::add);
        }
        return List.copyOf(result);
    }

    private static Observables beforeObservables(ResourceManager manager) {
        Map<String, Double> weights = new LinkedHashMap<>();
        manager.listResourceStacks("binding/observable", JSON).forEach((file, stack) -> {
            if (stack.isEmpty()) {
                return;
            }
            try (InputStream stream = stack.getLast().open()) {
                JsonObject json = JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                String id = json.has("id") ? json.get("id").getAsString()
                        : simpleName(file, "binding/observable");
                double weight = number(json, "weight", number(json, "value", 0.0));
                if (id != null) {
                    weights.put(id, weight);
                }
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        });
        return new Observables(Map.copyOf(weights));
    }

    private static Map<ResourceLocation, ItemBindingSpec> beforeItems(ResourceManager manager) {
        Map<ResourceLocation, ItemBindingSpec> result = new LinkedHashMap<>();
        manager.listResourceStacks("binding/item", JSON).forEach((file, stack) -> {
            if (stack.isEmpty()) {
                return;
            }
            try (InputStream stream = stack.getLast().open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                ResourceLocation itemId = json.isJsonObject() && json.getAsJsonObject().has("id")
                        ? ResourceLocation.tryParse(json.getAsJsonObject().get("id").getAsString())
                        : itemIdOf(file);
                ItemBindingSpec.CODEC.parse(JsonOps.INSTANCE, json).result()
                        .ifPresent(spec -> result.put(itemId, spec));
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        });
        return Map.copyOf(result);
    }

    private static MineralRules beforeMinerals(ResourceManager manager) {
        List<String> tags = new ArrayList<>();
        manager.listResourceStacks("binding/ore", JSON).forEach((file, stack) -> {
            if (stack.isEmpty()) {
                return;
            }
            try (InputStream stream = stack.getLast().open()) {
                JsonObject json = JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                if (json.has("tag")) {
                    tags.add(json.get("tag").getAsString());
                } else if (json.has("id")) {
                    tags.add(json.get("id").getAsString());
                }
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        });
        return new MineralRules(List.copyOf(tags));
    }

    private static Map<ResourceLocation, JsonElement> beforeTree(ResourceManager manager) {
        Map<ResourceLocation, JsonElement> result = new TreeMap<>();
        manager.listResourceStacks("binding", JSON).forEach((id, stack) -> {
            if (stack.isEmpty()) {
                return;
            }
            try (InputStream stream = stack.getLast().open()) {
                result.put(id, JsonParser.parseReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)));
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        });
        return result;
    }

    private static double number(JsonObject json, String key, double fallback) {
        return json.has(key) ? json.get(key).getAsDouble() : fallback;
    }

    private static String simpleName(ResourceLocation file, String registry) {
        String path = file.getPath();
        String prefix = registry + "/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        return tail.isEmpty() ? null : tail;
    }

    private static ResourceLocation itemIdOf(ResourceLocation file) {
        String path = file.getPath();
        String prefix = "binding/item/";
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        int slash = tail.indexOf('/');
        if (slash <= 0 || slash == tail.length() - 1) {
            return null;
        }
        return ResourceLocation.tryParse(tail.substring(0, slash) + ":" + tail.substring(slash + 1));
    }

    @SafeVarargs
    private static List<String> concatenate(List<String>... lists) {
        List<String> result = new ArrayList<>();
        for (List<String> list : lists) {
            result.addAll(list);
        }
        return List.copyOf(result);
    }

    private static void addDuplicateContribution(Map<ResourceLocation, List<String>> data) {
        ResourceLocation id = ResourceLocation.parse("elesora:binding/contribution/zz_probe.json");
        data.put(id, new ArrayList<>(List.of(
                "{\"id\":\"elesora:probe\",\"type\":\"elesora:light\",\"mode\":\"reservoir\"}",
                "{\"id\":\"elesora:probe\",\"type\":\"elesora:light\",\"mode\":\"process\"}")));
    }

    private static Map<ResourceLocation, List<String>> loadRepo() throws Exception {
        Map<ResourceLocation, List<String>> data = new TreeMap<>(
                Comparator.comparing(ResourceLocation::toString));
        for (String directory : concatenate(D2, D3, D4)) {
            Path path = BINDING.resolve(directory);
            if (!Files.isDirectory(path)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(path)) {
                Iterator<Path> iterator = files.filter(Files::isRegularFile)
                        .filter(p -> p.toString().endsWith(".json"))
                        .sorted(Comparator.comparing(Path::toString)).iterator();
                while (iterator.hasNext()) {
                    Path file = iterator.next();
                    String relative = BINDING.relativize(file).toString().replace('\\', '/');
                    ResourceLocation id = ResourceLocation.fromNamespaceAndPath("elesora",
                            "binding/" + relative);
                    data.put(id, new ArrayList<>(List.of(
                            new String(Files.readAllBytes(file), StandardCharsets.UTF_8))));
                }
            }
        }
        return data;
    }

    private static ResourceManager manager(Map<ResourceLocation, List<String>> data) {
        Map<ResourceLocation, List<Resource>> stacks = new LinkedHashMap<>();
        data.forEach((id, texts) -> {
            List<Resource> resources = new ArrayList<>();
            for (String text : texts) {
                resources.add(new Resource(null,
                        () -> new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8))));
            }
            stacks.put(id, resources);
        });
        InvocationHandler handler = (proxy, method, args) -> {
            String name = method.getName();
            return switch (name) {
                case "listResourceStacks" ->
                        filtered(stacks, (String) args[0], cast(args[1]));
                case "listResources" -> {
                    Map<ResourceLocation, Resource> flat = new LinkedHashMap<>();
                    filtered(stacks, (String) args[0], cast(args[1]))
                            .forEach((id, list) -> flat.put(id, list.getLast()));
                    yield flat;
                }
                case "getResourceStack" -> stacks.getOrDefault(args[0], List.of());
                case "getResource" -> {
                    List<Resource> list = stacks.get(args[0]);
                    yield list == null || list.isEmpty()
                            ? Optional.empty() : Optional.of(list.getLast());
                }
                case "getNamespaces" -> Set.of("elesora", "minecraft");
                case "listPacks" -> Stream.empty();
                case "close" -> null;
                case "toString" -> "MemoryResourceManager";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException(name);
            };
        };
        return (ResourceManager) Proxy.newProxyInstance(
                RefactorRuleSourceSwitch2Test.class.getClassLoader(),
                new Class<?>[]{ResourceManager.class}, handler);
    }

    private static Map<ResourceLocation, List<Resource>> filtered(
            Map<ResourceLocation, List<Resource>> stacks, String directory,
            Predicate<ResourceLocation> filter) {
        Map<ResourceLocation, List<Resource>> result = new LinkedHashMap<>();
        stacks.forEach((id, list) -> {
            if (id.getPath().startsWith(directory) && filter.test(id)) {
                result.put(id, list);
            }
        });
        return result;
    }

    private static String read(Resource resource) {
        try (InputStream stream = resource.open()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            throw new RuntimeException(error);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T cast(Object value) {
        return (T) value;
    }

    private static Object invoke(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = RulesReloadListener.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(null, args);
    }
}
