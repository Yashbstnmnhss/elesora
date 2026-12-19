package com.agsl.elesora.refactor;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.rules.RuleResources;
import com.agsl.elesora.rules.RulesReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorRuleResourcesTest {
    private static final Predicate<ResourceLocation> JSON = id -> id.getPath().endsWith(".json");
    private static final String[] DIRECTORIES = {
            "binding",
            "binding/value",
            "binding/count",
            "preds",
            "binding/container",
            "binding/observable",
            "binding/axis",
            "binding/volume",
            "binding/ore",
            "binding/item",
            "binding/food/overrides",
            "recipe",
            "loot_table"
    };

    @Test
    void everyStackEntryPointMatchesItsLegacyCollection() {
        FakeManager manager = fixture();

        for (String directory : DIRECTORIES) {
            if (directory.equals("preds") || directory.equals("binding/food/overrides")) {
                continue;
            }
            List<String> legacy = legacyPathOrder(manager, directory);
            List<String> actual = describe(RuleResources.collect(manager, directory, JSON));
            assertIterableEquals(legacy, actual, "collect: " + directory);
        }

        assertIterableEquals(legacyPredicates(manager),
                describe(RuleResources.collectByNamespace(manager, "preds", JSON)), "loadPredicates");
        assertIterableEquals(legacyFoodOverrides(manager),
                describe(RuleResources.collectByNamespace(manager, "binding/food/overrides", JSON)),
                "loadFoodOverrides");
    }

    @Test
    void namespaceOrderingIsNotFoldedIntoPathOrdering() {
        FakeManager manager = fixture();
        List<String> byPath = describe(RuleResources.collect(manager, "binding", JSON));
        List<String> byNamespace = describe(RuleResources.collectByNamespace(manager, "binding", JSON));
        assertNotEquals(byPath, byNamespace);
        assertIterableEquals(legacyPredicatesFor("binding", manager),
                describe(RuleResources.collectByNamespace(manager, "binding", JSON)));
    }

    private static final class CaptureAppender extends AbstractAppender {
        private final List<String> lines = new CopyOnWriteArrayList<>();

        private CaptureAppender() {
            super("refactor-rule-resources-capture", null, null, true, new Property[0]);
        }

        @Override
        public void append(LogEvent event) {
            lines.add(event.getLevel().name() + " " + event.getMessage().getFormattedMessage());
        }
    }

    private static final class Capture implements AutoCloseable {
        private final org.apache.logging.log4j.core.Logger logger;
        private final CaptureAppender appender;

        private Capture() {
            logger = (org.apache.logging.log4j.core.Logger) LogManager.getLogger(Elesora.LOGGER.getName());
            appender = new CaptureAppender();
            appender.start();
            logger.addAppender(appender);
        }

        private List<String> lines() {
            return List.copyOf(appender.lines);
        }

        @Override
        public void close() {
            logger.removeAppender(appender);
            appender.stop();
        }
    }

    @Test
    void failureMessageCarriesFullResourcePath() throws Exception {
        Method loadTree = RulesReloadListener.class.getDeclaredMethod(
                "loadTree", ResourceManager.class, String.class);
        loadTree.setAccessible(true);
        List<String> messages;
        try (Capture capture = new Capture()) {
            loadTree.invoke(null, fixture(), "binding");
            messages = capture.lines();
        }
        assertTrue(messages.stream().anyMatch(message -> message.contains("elesora:binding/broken.json")),
                () -> "expected full path in warn messages, got " + messages);
    }

    private static List<String> legacyPathOrder(ResourceManager manager, String directory) {
        List<String> result = new ArrayList<>();
        manager.listResourceStacks(directory, JSON).forEach((id, stack) -> {
            if (stack.isEmpty()) {
                return;
            }
            result.add(id + "|" + content(stack.getLast()));
        });
        return result;
    }

    private static List<String> legacyPredicates(ResourceManager manager) {
        return legacyPredicatesFor("preds", manager);
    }

    private static List<String> legacyPredicatesFor(String directory, ResourceManager manager) {
        Map<ResourceLocation, List<Resource>> files = new LinkedHashMap<>(manager.listResourceStacks(directory, JSON));
        List<ResourceLocation> ids = new ArrayList<>(files.keySet());
        ids.sort(Comparator.comparing(ResourceLocation::toString));
        List<String> result = new ArrayList<>();
        for (ResourceLocation id : ids) {
            List<Resource> stack = files.get(id);
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            result.add(id + "|" + content(stack.getLast()));
        }
        return result;
    }

    private static List<String> legacyFoodOverrides(ResourceManager manager) {
        Map<ResourceLocation, List<Resource>> files =
                new TreeMap<>(Comparator.comparing(ResourceLocation::toString));
        files.putAll(manager.listResourceStacks("binding/food/overrides", JSON));
        List<String> result = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<Resource>> item : files.entrySet()) {
            List<Resource> stack = item.getValue();
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            result.add(item.getKey() + "|" + content(stack.getLast()));
        }
        return result;
    }

    private static List<String> describe(List<RuleResources.Entry> entries) {
        List<String> result = new ArrayList<>();
        for (RuleResources.Entry entry : entries) {
            result.add(entry.source() + "|" + content(entry.resource()));
        }
        return result;
    }

    private static String content(Resource resource) {
        try (InputStream stream = resource.open()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            return "!" + error.getMessage();
        }
    }

    private static FakeManager fixture() {
        FakeManager manager = new FakeManager();
        for (String directory : DIRECTORIES) {
            manager.add(directory, "zzz", "a.json", "{\"v\":\"low\"}", "{\"v\":\"high\"}");
            manager.add(directory, "elesora", "z.json", "{\"v\":\"elesora\"}");
            manager.add(directory, "aaa", "m.json");
            manager.add(directory, "minecraft", "b.json", "{\"v\":\"mc\"}");
            manager.add(directory, "elesora", "ignored.txt", "{\"v\":\"no\"}");
        }
        manager.add("binding", "elesora", "broken.json", "!fail");
        return manager;
    }

    private static final class FakeManager implements ResourceManager {
        private final Map<String, Map<ResourceLocation, List<Resource>>> stacks = new LinkedHashMap<>();

        FakeManager add(String directory, String namespace, String path, String... payloads) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, directory + "/" + path);
            List<Resource> stack = new ArrayList<>();
            for (String payload : payloads) {
                stack.add(new Resource(null, () -> {
                    if ("!fail".equals(payload)) {
                        throw new IOException("boom");
                    }
                    return new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8));
                }));
            }
            stacks.computeIfAbsent(directory, key -> new TreeMap<>()).put(id, stack);
            return this;
        }

        @Override
        public Set<String> getNamespaces() {
            return Set.of("aaa", "elesora", "minecraft", "zzz");
        }

        @Override
        public Optional<Resource> getResource(ResourceLocation id) {
            return Optional.empty();
        }

        @Override
        public List<Resource> getResourceStack(ResourceLocation id) {
            for (Map<ResourceLocation, List<Resource>> byId : stacks.values()) {
                List<Resource> stack = byId.get(id);
                if (stack != null) {
                    return stack;
                }
            }
            return List.of();
        }

        @Override
        public Map<ResourceLocation, Resource> listResources(String directory,
                                                             Predicate<ResourceLocation> filter) {
            Map<ResourceLocation, Resource> result = new TreeMap<>();
            for (Map.Entry<ResourceLocation, List<Resource>> item : listResourceStacks(directory, filter).entrySet()) {
                if (!item.getValue().isEmpty()) {
                    result.put(item.getKey(), item.getValue().getLast());
                }
            }
            return result;
        }

        @Override
        public Map<ResourceLocation, List<Resource>> listResourceStacks(String directory,
                                                                        Predicate<ResourceLocation> filter) {
            Map<ResourceLocation, List<Resource>> result = new TreeMap<>();
            for (Map.Entry<ResourceLocation, List<Resource>> item
                    : stacks.getOrDefault(directory, Map.of()).entrySet()) {
                if (filter.test(item.getKey())) {
                    result.put(item.getKey(), item.getValue());
                }
            }
            return result;
        }

        @Override
        public Stream<PackResources> listPacks() {
            return Stream.empty();
        }
    }
}
