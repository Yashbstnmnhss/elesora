package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.VolumeHolder;
import com.agsl.elesora.binding.VolumeRules;
import com.agsl.elesora.binding.domain.food.FoodObservable;
import com.agsl.elesora.binding.domain.food.FoodOverrideSpec;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.rules.RuleSlices;
import com.agsl.elesora.rules.RulesReloadListener;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorReadOnlySliceTest {
    private static final Path LISTENER =
            Path.of("src/main/java/com/agsl/elesora/rules/RulesReloadListener.java");
    private static final VolumeRules ORIGINAL_VOLUME = VolumeHolder.get();
    private static final Map<ResourceLocation, FoodObservable> ORIGINAL_OBSERVABLES =
            FoodSystem.observables();
    private static final Map<ResourceLocation, FoodOverrideSpec> ORIGINAL_OVERRIDES =
            FoodSystem.overrides();

    private static final String PREPARE_START = "CompletableFuture.supplyAsync(() -> {";
    private static final String PREPARE_END = "}, prepareExecutor);";
    private static final String APPLY_START = "RulesSnapshot snapshot = prepared.join();";
    private static final String APPLY_END = "}, applyExecutor);";
    private static final String PUBLISH_START = "private static void publishFood(RuleSlices slices) {";

    @AfterEach
    void restore() {
        VolumeHolder.set(ORIGINAL_VOLUME);
        FoodSystem.setObservables(ORIGINAL_OBSERVABLES);
        FoodSystem.setOverrides(ORIGINAL_OVERRIDES);
    }

    @Test
    void preparePhaseWritesNoHolderAndReadsNoPublishedGeneration() throws IOException {
        List<String> prepare = region(read(), PREPARE_START, PREPARE_END);
        List<String> writes = prepare.stream().map(String::trim)
                .filter(line -> line.contains(".set(")).toList();
        assertTrue(writes.stream().allMatch(line -> line.startsWith("extras.set(")
                        || line.startsWith("slices.set(") || line.startsWith("candidate.set(")),
                "prepare must only fill its own local candidate carriers: " + writes);
        assertFalse(writes.isEmpty(), "prepare must fill a local candidate carrier");
        assertTrue(prepare.stream().noneMatch(line -> line.contains("FoodSystem.set")),
                "prepare must not write published food globals");
        assertTrue(prepare.stream().noneMatch(line -> line.contains("LootTagCollector.add")),
                "prepare must not write published tag globals");
        assertTrue(prepare.stream().noneMatch(line -> line.matches(
                        ".*\\b[A-Za-z_][A-Za-z0-9_.]*Holder\\.(get|all|of|byId|matches|size)\\s*\\(.*")),
                "prepare must not read previous-generation holders");
    }

    @Test
    void assemblySideOwnsEveryPublishedSet() throws IOException {
        List<String> lines = read();
        List<String> prepare = region(lines, PREPARE_START, PREPARE_END);
        List<String> apply = region(lines, APPLY_START, APPLY_END);
        List<String> publish = publishHelper(lines);
        int applySets = 0;
        for (String line : lines) {
            if (!line.contains(".set(")) {
                continue;
            }
            String trimmed = line.trim();
            if (prepare.contains(line)) {
                assertTrue(trimmed.startsWith("extras.set(") || trimmed.startsWith("slices.set(")
                                || trimmed.startsWith("candidate.set("),
                        "prepare set outside local carrier: " + trimmed);
            } else if (apply.contains(line)) {
                applySets++;
            } else if (publish.contains(line)) {
                assertTrue(trimmed.startsWith("FoodSystem.set"),
                        "publish helper must only write food globals: " + trimmed);
            } else {
                throw new AssertionError("set outside prepare, apply and publish helper: " + trimmed);
            }
        }
        assertTrue(applySets >= 60, "apply must publish the holder groups, got " + applySets);
        assertTrue(lines.stream().anyMatch(line -> line.trim().startsWith("publishFood(")),
                "food slice must be published through the assembly helper (inside the single publication writer)");
        assertTrue(publish.stream().anyMatch(line -> line.contains("FoodSystem.setObservables(")),
                "food observables must be published on the assembly side");
        assertTrue(publish.stream().anyMatch(line -> line.contains("FoodSystem.setOverrides(")),
                "food overrides must be published on the assembly side");
    }

    @Test
    void foodSliceIsBuiltFromExplicitCandidateAndKeepsPublishedGlobalsUntouchedUntilAssembly()
            throws Exception {
        ResourceLocation previous = ResourceLocation.parse("elesora:r15_previous");
        ResourceLocation candidate = ResourceLocation.parse("elesora:r15_candidate");
        Map<ResourceLocation, FoodObservable> previousObservables =
                Map.of(previous, new FoodObservable(1, 0.1, List.of(), null));
        Map<ResourceLocation, FoodOverrideSpec> previousOverrides = Map.of(previous,
                new FoodOverrideSpec(previous, 2, 0.2, List.of()));
        FoodSystem.setObservables(previousObservables);
        FoodSystem.setOverrides(previousOverrides);

        Map<ResourceLocation, FoodObservable> explicitObservables = new HashMap<>();
        explicitObservables.put(candidate, new FoodObservable(4, 0.3, List.of(), null));
        Map<ResourceLocation, FoodOverrideSpec> explicitOverrides = Map.of(candidate,
                new FoodOverrideSpec(candidate, 6, 0.6, List.of()));
        RuleSlices slices = new RuleSlices(explicitObservables, explicitOverrides);

        assertEquals(explicitObservables, slices.foodObservables());
        assertEquals(explicitOverrides, slices.foodOverrides());
        assertEquals(previousObservables, FoodSystem.observables(),
                "building the candidate must not write published observables");
        assertEquals(previousOverrides, FoodSystem.overrides(),
                "building the candidate must not write published overrides");
        explicitObservables.clear();
        assertEquals(1, slices.foodObservables().size(), "slice must be an immutable copy");

        Method publish = RulesReloadListener.class.getDeclaredMethod("publishFood", RuleSlices.class);
        publish.setAccessible(true);
        publish.invoke(null, slices);

        assertEquals(slices.foodObservables(), FoodSystem.observables());
        assertEquals(slices.foodOverrides(), FoodSystem.overrides());
        assertEquals(slices.foodObservables().get(candidate), FoodSystem.observable(candidate));
    }

    @Test
    void completeCandidateExposesEveryGroupAsTheSameReadOnlySlice() throws Exception {
        Class<?> snapshotType = Class.forName("com.agsl.elesora.rules.RulesSnapshot");
        Class<?> viewsType = Class.forName("com.agsl.elesora.rules.ViewSpecs");
        Object snapshot = completeRecord(snapshotType);
        Object views = completeRecord(viewsType);
        Map<ResourceLocation, FoodObservable> observables = Map.of(
                ResourceLocation.parse("elesora:r15_full"), new FoodObservable(3, 0.4, List.of(), null));
        Map<ResourceLocation, FoodOverrideSpec> overrides = Map.of(ResourceLocation.parse("elesora:r15_full"),
                new FoodOverrideSpec(ResourceLocation.parse("elesora:r15_full"), 5, 0.5, List.of()));

        Constructor<?> constructor = RuleSlices.class.getDeclaredConstructor(
                snapshotType, viewsType, Map.class, Map.class);
        constructor.setAccessible(true);
        RuleSlices slices = (RuleSlices) constructor.newInstance(snapshot, views, observables, overrides);

        assertSame(snapshot, invoke(slices, "snapshot"));
        assertSame(views, invoke(slices, "views"));
        assertEquals(observables, slices.foodObservables());
        assertEquals(overrides, slices.foodOverrides());
        assertEquals(snapshotType.getRecordComponents().length, 37);
        assertEquals(viewsType.getRecordComponents().length, 38);
    }

    @Test
    void existingPublicGetStillReturnsTheAssemblyProvidedValue() {
        VolumeRules candidate = new VolumeRules(7.5, Map.of("elesora:bulk", 2.0));
        VolumeHolder.set(candidate);
        assertSame(candidate, VolumeHolder.get());
        assertEquals(7.5, VolumeHolder.get().fallback());
        assertEquals(2.0, VolumeHolder.get().tags().get("elesora:bulk"));
    }

    private static Object invoke(RuleSlices slices, String name) throws Exception {
        Method method = RuleSlices.class.getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(slices);
    }

    private static Object completeRecord(Class<?> type) throws Exception {
        Constructor<?> constructor = java.util.Arrays.stream(type.getDeclaredConstructors())
                .max(Comparator.comparingInt(Constructor::getParameterCount)).orElseThrow();
        constructor.setAccessible(true);
        Class<?>[] parameters = constructor.getParameterTypes();
        Object[] arguments = new Object[parameters.length];
        for (int index = 0; index < parameters.length; index++) {
            arguments[index] = sample(parameters[index]);
        }
        return constructor.newInstance(arguments);
    }

    private static Object sample(Class<?> type) {
        if (type == long.class) {
            return 42L;
        }
        if (type == boolean.class) {
            return true;
        }
        if (type == int.class) {
            return 7;
        }
        if (type == double.class) {
            return 1.25;
        }
        if (List.class.isAssignableFrom(type)) {
            return List.of("r15");
        }
        if (Map.class.isAssignableFrom(type)) {
            return Map.of("r15", "slice");
        }
        if (Set.class.isAssignableFrom(type)) {
            return Set.of("r15");
        }
        return null;
    }

    private static List<String> read() throws IOException {
        return Files.readAllLines(LISTENER, StandardCharsets.UTF_8);
    }

    private static List<String> region(List<String> lines, String start, String end) {
        int from = -1;
        int to = -1;
        for (int index = 0; index < lines.size(); index++) {
            if (from < 0 && lines.get(index).contains(start)) {
                from = index;
            } else if (from >= 0 && lines.get(index).contains(end)) {
                to = index;
                break;
            }
        }
        assertTrue(from >= 0 && to > from, "region " + start + " .. " + end + " not found");
        return lines.subList(from, to);
    }

    private static List<String> publishHelper(List<String> lines) {
        int from = -1;
        int to = -1;
        for (int index = 0; index < lines.size(); index++) {
            if (from < 0 && lines.get(index).contains(PUBLISH_START)) {
                from = index;
            } else if (from >= 0 && "    }".equals(lines.get(index))) {
                to = index + 1;
                break;
            }
        }
        assertTrue(from >= 0 && to > from, "publish helper not found");
        return lines.subList(from, to);
    }
}
