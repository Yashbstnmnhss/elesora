package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.BlockPropertyOverride;
import com.agsl.elesora.binding.ReactionSpec;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.binding.domain.DomainSpec;
import com.agsl.elesora.binding.domain.food.FoodObservable;
import com.agsl.elesora.binding.domain.food.FoodOverrideSpec;
import com.agsl.elesora.binding.domain.food.FoodOverrides;
import com.agsl.elesora.binding.firework.FireworkSpec;
import com.agsl.elesora.binding.medium.MediumSpec;
import com.agsl.elesora.binding.medium.RoleSpec;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerViewSpec;
import com.agsl.elesora.container.ContainerSpec;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.rules.RuleResources;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorRuleSourceSwitch3Test {
    private static final Predicate<ResourceLocation> JSON = id -> id.getPath().endsWith(".json");

    private record Batch(String path, int count, Function<JsonElement, com.mojang.serialization.DataResult<?>> decoder) {
    }

    private record Observed(ResourceLocation source, String data) {
    }

    private static final List<Batch> D5 = List.of(
            new Batch("container", 16, json -> ContainerSpec.CODEC.parse(JsonOps.INSTANCE, json)),
            new Batch("container_content", 10, ContainerContentSpec::decode),
            new Batch("container_view", 6, ContainerViewSpec::decode),
            new Batch("absorbent", 1, AbsorbentSpec::decode),
            new Batch("medium", 6, MediumSpec::decode),
            new Batch("atmosphere", 3, com.agsl.elesora.binding.AtmosphereSpec::decode));

    private static final List<Batch> D6 = List.of(
            new Batch("conversion", 41, ConversionSpec::decode),
            new Batch("reaction", 64, ReactionSpec::decode),
            new Batch("role", 10, RoleSpec::decode),
            new Batch("domain", 17, DomainSpec::decode),
            new Batch("block_property", 4, BlockPropertyOverride::decode));

    private static final List<Batch> D7 = List.of(
            new Batch("equipment", 4, com.agsl.elesora.binding.EquipmentSpec::decode),
            new Batch("potion", 2, com.agsl.elesora.binding.PotionSpec::decode),
            new Batch("firework", 11, FireworkSpec::decode));

    private static final PackResources PACK = new PackResources() {
        @Override
        public IoSupplier<InputStream> getRootResource(String... paths) {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
            return null;
        }

        @Override
        public void listResources(PackType type, String startingPath, String path, ResourceOutput output) {
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return Set.of();
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
            return null;
        }

        @Override
        public PackLocationInfo location() {
            return null;
        }

        @Override
        public void close() {
        }
    };

    private static Resource resource(byte[] data) {
        return new Resource(PACK, () -> new ByteArrayInputStream(data));
    }

    private static Resource resource(String data) {
        return resource(data.getBytes(StandardCharsets.UTF_8));
    }

    private static final class FakeManager implements ResourceManager {
        private final Map<ResourceLocation, List<Resource>> stacks = new LinkedHashMap<>();

        void add(ResourceLocation id, Resource... resources) {
            stacks.put(id, List.of(resources));
        }

        @Override
        public Optional<Resource> getResource(ResourceLocation id) {
            List<Resource> stack = getResourceStack(id);
            return stack.isEmpty() ? Optional.empty() : Optional.of(stack.getLast());
        }

        @Override
        public Set<String> getNamespaces() {
            Set<String> namespaces = new LinkedHashSet<>();
            for (ResourceLocation id : stacks.keySet()) {
                namespaces.add(id.getNamespace());
            }
            return Set.copyOf(namespaces);
        }

        @Override
        public List<Resource> getResourceStack(ResourceLocation id) {
            return stacks.getOrDefault(id, List.of());
        }

        @Override
        public Map<ResourceLocation, Resource> listResources(String prefix, Predicate<ResourceLocation> filter) {
            Map<ResourceLocation, Resource> result = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, List<Resource>> entry : stacks.entrySet()) {
                if (under(prefix, entry.getKey()) && filter.test(entry.getKey())
                        && !entry.getValue().isEmpty()) {
                    result.put(entry.getKey(), entry.getValue().getLast());
                }
            }
            return result;
        }

        @Override
        public Map<ResourceLocation, List<Resource>> listResourceStacks(String prefix,
                                                                        Predicate<ResourceLocation> filter) {
            Map<ResourceLocation, List<Resource>> result = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, List<Resource>> entry : stacks.entrySet()) {
                if (under(prefix, entry.getKey()) && filter.test(entry.getKey())) {
                    result.put(entry.getKey(), entry.getValue());
                }
            }
            return result;
        }

        @Override
        public Stream<PackResources> listPacks() {
            return Stream.empty();
        }
    }

    private static boolean under(String prefix, ResourceLocation id) {
        if (prefix.isEmpty()) {
            return true;
        }
        String path = id.getPath();
        return path.equals(prefix) || path.startsWith(prefix.endsWith("/") ? prefix : prefix + "/");
    }

    private static String text(Resource resource) {
        try (InputStream stream = resource.open()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            throw new RuntimeException(error);
        }
    }

    private static Observed observed(ResourceLocation source, Resource resource) {
        return new Observed(source, text(resource));
    }

    private static List<Observed> legacyCollect(FakeManager manager, String directory,
                                                Predicate<ResourceLocation> filter) {
        List<Observed> result = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<Resource>> entry
                : manager.listResourceStacks(directory, filter).entrySet()) {
            List<Resource> stack = entry.getValue();
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            result.add(observed(entry.getKey(), stack.getLast()));
        }
        return result;
    }

    private static List<Observed> legacyCollectByNamespace(FakeManager manager, String directory,
                                                           Predicate<ResourceLocation> filter) {
        Map<ResourceLocation, List<Resource>> ordered =
                new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
        ordered.putAll(manager.listResourceStacks(directory, filter));
        List<Observed> result = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<Resource>> entry : ordered.entrySet()) {
            List<Resource> stack = entry.getValue();
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            result.add(observed(entry.getKey(), stack.getLast()));
        }
        return result;
    }

    private static List<Observed> ruleCollect(FakeManager manager, String directory,
                                              Predicate<ResourceLocation> filter) {
        List<Observed> result = new ArrayList<>();
        for (RuleResources.Entry entry : RuleResources.collect(manager, directory, filter)) {
            result.add(observed(entry.source(), entry.resource()));
        }
        return result;
    }

    private static List<Observed> ruleCollectByNamespace(FakeManager manager, String directory,
                                                         Predicate<ResourceLocation> filter) {
        List<Observed> result = new ArrayList<>();
        for (RuleResources.Entry entry : RuleResources.collectByNamespace(manager, directory, filter)) {
            result.add(observed(entry.source(), entry.resource()));
        }
        return result;
    }

    private static Map<ResourceLocation, JsonElement> treeOf(List<Observed> observed) {
        Map<ResourceLocation, JsonElement> tree = new TreeMap<>();
        for (Observed entry : observed) {
            tree.put(entry.source(), JsonParser.parseString(entry.data()));
        }
        return tree;
    }

    private static List<String> decodeAll(Map<ResourceLocation, JsonElement> tree, String type,
                                          Function<JsonElement, com.mojang.serialization.DataResult<?>> decoder,
                                          AtomicInteger calls) {
        String prefix = "binding/" + type + "/";
        List<String> result = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : tree.entrySet()) {
            if (!entry.getKey().getPath().startsWith(prefix)) {
                continue;
            }
            calls.incrementAndGet();
            decoder.apply(entry.getValue()).result()
                    .ifPresent(value -> result.add(entry.getKey() + "=" + value));
        }
        return result;
    }

    private static FakeManager shippedBinding() throws Exception {
        URL url = RefactorRuleSourceSwitch3Test.class.getResource("/data/elesora/binding");
        assertNotNull(url, "binding datapack must ship with the mod");
        Path root = Paths.get(url.toURI());
        FakeManager manager = new FakeManager();
        try (Stream<Path> files = Files.walk(root)) {
            List<Path> paths = files.filter(path -> path.toString().endsWith(".json")).sorted().toList();
            for (Path path : paths) {
                String relative = root.relativize(path).toString().replace('\\', '/');
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("elesora", "binding/" + relative);
                manager.add(id, resource(Files.readAllBytes(path)));
            }
        }
        return manager;
    }

    private static Map<ResourceLocation, String> containerDirect(List<Observed> observed) {
        Map<ResourceLocation, String> direct = new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
        for (Observed entry : observed) {
            JsonObject json = JsonParser.parseString(entry.data()).getAsJsonObject();
            ContainerSpec spec = ContainerSpec.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            direct.put(ResourceLocation.parse(json.get("id").getAsString()), spec.toString());
        }
        return direct;
    }

    private static ResourceLocation foodOverrideIdOf(ResourceLocation file, String directory) {
        String prefix = "binding/" + directory + "/";
        String path = file.getPath();
        if (!path.startsWith(prefix) || !path.endsWith(".json")) {
            return null;
        }
        String tail = path.substring(prefix.length(), path.length() - ".json".length());
        int slash = tail.indexOf('/');
        return slash > 0 && slash < tail.length() - 1
                ? ResourceLocation.tryParse(tail.substring(0, slash) + ":" + tail.substring(slash + 1))
                : ResourceLocation.tryParse(tail);
    }

    private static List<String> foodOverrides(List<Observed> observed) {
        Map<ResourceLocation, String> result = new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
        for (Observed entry : observed) {
            ResourceLocation pathId = foodOverrideIdOf(entry.source(), "food/overrides");
            FoodOverrideSpec spec = FoodOverrideSpec.decode(JsonParser.parseString(entry.data()), pathId)
                    .result().orElseThrow();
            if (result.put(spec.id(), spec.toString()) != null) {
                throw new IllegalStateException("duplicate food override " + spec.id());
            }
        }
        return List.copyOf(result.values());
    }

    @Test
    void d5CollectionMatchesLegacyByDirectory() throws Exception {
        FakeManager manager = shippedBinding();
        for (Batch batch : D5) {
            List<Observed> legacy = legacyCollect(manager, "binding/" + batch.path(), JSON);
            List<Observed> now = ruleCollect(manager, "binding/" + batch.path(), JSON);
            assertEquals(batch.count(), legacy.size(), batch.path() + " legacy count");
            assertEquals(legacy, now, batch.path() + " selected source and bytes");
            assertEquals(legacyCollectByNamespace(manager, "binding/" + batch.path(), JSON),
                    ruleCollectByNamespace(manager, "binding/" + batch.path(), JSON),
                    batch.path() + " namespace ordering");
        }
    }

    @Test
    void d6CollectionMatchesLegacyByDirectory() throws Exception {
        FakeManager manager = shippedBinding();
        for (Batch batch : D6) {
            List<Observed> legacy = legacyCollect(manager, "binding/" + batch.path(), JSON);
            List<Observed> now = ruleCollect(manager, "binding/" + batch.path(), JSON);
            assertEquals(batch.count(), legacy.size(), batch.path() + " legacy count");
            assertEquals(legacy, now, batch.path() + " selected source and bytes");
            assertEquals(legacyCollectByNamespace(manager, "binding/" + batch.path(), JSON),
                    ruleCollectByNamespace(manager, "binding/" + batch.path(), JSON),
                    batch.path() + " namespace ordering");
        }
    }

    @Test
    void d7CollectionMatchesLegacyByDirectory() throws Exception {
        FakeManager manager = shippedBinding();
        for (Batch batch : D7) {
            List<Observed> legacy = legacyCollect(manager, "binding/" + batch.path(), JSON);
            List<Observed> now = ruleCollect(manager, "binding/" + batch.path(), JSON);
            assertEquals(batch.count(), legacy.size(), batch.path() + " legacy count");
            assertEquals(legacy, now, batch.path() + " selected source and bytes");
            assertEquals(legacyCollectByNamespace(manager, "binding/" + batch.path(), JSON),
                    ruleCollectByNamespace(manager, "binding/" + batch.path(), JSON),
                    batch.path() + " namespace ordering");
        }
        List<Observed> legacyFood = legacyCollectByNamespace(manager, "binding/food/overrides", JSON);
        List<Observed> nowFood = ruleCollectByNamespace(manager, "binding/food/overrides", JSON);
        assertEquals(1, legacyFood.size(), "food override count");
        assertEquals(legacyFood, nowFood, "food override selected source and bytes");
    }

    @Test
    void decodeResultsAndKeysMatchLegacyInAllBatches() throws Exception {
        FakeManager manager = shippedBinding();
        Map<ResourceLocation, JsonElement> legacyTree =
                treeOf(legacyCollect(manager, "binding", JSON));
        Map<ResourceLocation, JsonElement> nowTree =
                treeOf(ruleCollect(manager, "binding", JSON));
        assertEquals(legacyTree, nowTree, "whole binding tree keys and json");
        List<Batch> batches = new ArrayList<>();
        batches.addAll(D5);
        batches.addAll(D6);
        batches.addAll(D7);
        for (Batch batch : batches) {
            AtomicInteger legacyCalls = new AtomicInteger();
            AtomicInteger nowCalls = new AtomicInteger();
            List<String> legacyDecoded = decodeAll(legacyTree, batch.path(), batch.decoder(), legacyCalls);
            List<String> nowDecoded = decodeAll(nowTree, batch.path(), batch.decoder(), nowCalls);
            assertEquals(batch.count(), legacyCalls.get(), batch.path() + " legacy decode calls");
            assertEquals(batch.count(), nowCalls.get(), batch.path() + " rule decode calls");
            assertEquals(batch.count(), legacyDecoded.size(),
                    batch.path() + " shipped entries must decode: " + legacyDecoded);
            assertEquals(legacyDecoded, nowDecoded, batch.path() + " decoded keys and results");
        }
    }

    @Test
    void overrideStackSelectsLastAndSkipsEmptyStacks() {
        ResourceLocation id = ResourceLocation.parse("elesora:binding/container/minecraft/furnace.json");
        ResourceLocation empty = ResourceLocation.parse("elesora:binding/container/minecraft/empty.json");
        FakeManager manager = new FakeManager();
        manager.add(id, resource("first"), resource("middle"), resource("last"));
        manager.add(empty);

        List<Observed> legacy = legacyCollect(manager, "binding/container", JSON);
        List<Observed> now = ruleCollect(manager, "binding/container", JSON);
        assertEquals(List.of(new Observed(id, "last")), legacy);
        assertEquals(legacy, now);
        assertEquals("last", text(RuleResources.get(manager, id).orElseThrow()));
        assertEquals("last", text(manager.getResource(id).orElseThrow()));
        assertTrue(RuleResources.get(manager, empty).isEmpty());
        assertNotEquals("first", text(RuleResources.get(manager, id).orElseThrow()));
    }

    @Test
    void namespaceCollectionOrdersAcrossNamespaces() {
        ResourceLocation minecraft = ResourceLocation.parse("minecraft:binding/container/aaa.json");
        ResourceLocation elesora = ResourceLocation.parse("elesora:binding/container/zzz.json");
        FakeManager manager = new FakeManager();
        manager.add(minecraft, resource("minecraft"));
        manager.add(elesora, resource("elesora"));

        List<Observed> legacy = legacyCollectByNamespace(manager, "binding/container", JSON);
        List<Observed> now = ruleCollectByNamespace(manager, "binding/container", JSON);
        assertEquals(List.of(new Observed(elesora, "elesora"), new Observed(minecraft, "minecraft")), legacy);
        assertEquals(legacy, now);
        assertEquals(List.of(elesora.toString(), minecraft.toString()),
                ruleCollect(manager, "binding/container", JSON).stream()
                        .map(entry -> entry.source().toString()).sorted().toList());
    }

    @Test
    void containerHasSingleAuthoritativeResult() throws Exception {
        FakeManager manager = shippedBinding();
        List<Observed> legacy = legacyCollect(manager, "binding/container", JSON);
        List<Observed> now = ruleCollect(manager, "binding/container", JSON);
        assertEquals(16, legacy.size());
        assertEquals(containerDirect(legacy), containerDirect(now));
        Set<ResourceLocation> content = new LinkedHashSet<>(
                ruleCollect(manager, "binding/container_content", JSON).stream()
                        .map(Observed::source).toList());
        Set<ResourceLocation> view = new LinkedHashSet<>(
                ruleCollect(manager, "binding/container_view", JSON).stream()
                        .map(Observed::source).toList());
        Set<ResourceLocation> container = new LinkedHashSet<>(legacy.stream().map(Observed::source).toList());
        assertEquals(0, countOverlap(container, content));
        assertEquals(0, countOverlap(container, view));
        assertEquals(0, countOverlap(content, view));
    }

    private static int countOverlap(Set<ResourceLocation> left, Set<ResourceLocation> right) {
        int count = 0;
        for (ResourceLocation id : left) {
            if (right.contains(id)) {
                count++;
            }
        }
        return count;
    }

    @Test
    void foodOverrideIntersectionHasOneAuthoritativeResult() throws Exception {
        FakeManager manager = shippedBinding();
        List<Observed> legacy = legacyCollectByNamespace(manager, "binding/food/overrides", JSON);
        List<Observed> now = ruleCollectByNamespace(manager, "binding/food/overrides", JSON);
        List<String> legacyOverrides = foodOverrides(legacy);
        List<String> nowOverrides = foodOverrides(now);
        assertEquals(1, legacyOverrides.size());
        assertEquals(legacyOverrides, nowOverrides);

        ResourceLocation golden = ResourceLocation.parse("minecraft:golden_apple");
        ResourceLocation apple = ResourceLocation.parse("minecraft:apple");
        FoodObservable generatedGolden = new FoodObservable(4, 0.3, List.of(), null);
        FoodObservable generatedApple = new FoodObservable(4, 0.3, List.of(), null);
        Map<ResourceLocation, FoodObservable> generated = Map.of(golden, generatedGolden, apple, generatedApple);

        FoodOverrideSpec spec = FoodOverrideSpec.decode(
                JsonParser.parseString(legacy.getFirst().data()),
                foodOverrideIdOf(legacy.getFirst().source(), "food/overrides")).result().orElseThrow();
        assertEquals(golden, spec.id());
        assertEquals(1, FoodOverrides.index(List.of(spec, FoodOverrideSpec.decode(
                JsonParser.parseString(now.getFirst().data()),
                foodOverrideIdOf(now.getFirst().source(), "food/overrides")).result().orElseThrow())).size());

        Map<ResourceLocation, FoodObservable> applied = FoodOverrides.apply(generated, List.of(spec));
        assertEquals(2, applied.size());
        assertEquals(generatedApple, applied.get(apple));
        FoodObservable expectedGolden = new FoodObservable(4, 1.2, List.of(
                new FoodObservable.Effect(ResourceLocation.parse("absorption"), 1.0f),
                new FoodObservable.Effect(ResourceLocation.parse("regeneration"), 1.0f)), null);
        assertEquals(expectedGolden, applied.get(golden));
        assertFalse(applied.get(golden).equals(generatedGolden));
    }
}
