package com.agsl.elesora.binding;

import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerViewSpec;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbPotionOwnershipTest {
    private static final double EPS = 1.0e-12;
    private static final ResourceLocation GLASS_BOTTLE = ResourceLocation.parse("minecraft:glass_bottle");
    private static final String WATER_ID = "minecraft:water";
    private static final String WART_ID = "minecraft:nether_wart";
    private static final String SUGAR_ID = "minecraft:sugar";
    private static final String EYE_ID = "minecraft:fermented_spider_eye";
    private static final String ALT_ID = "minecraft:honey_bottle";
    private static final List<String> LINES = new ArrayList<>();

    private static PotionContentRules previousRules;
    private static PotionContentRules shippedRules;
    private static PotionSpec swiftness;
    private static PotionSpec weakness;
    private static ContainerViewSpec potionView;

    @BeforeAll
    static void setUp() throws IOException {
        previousRules = PotionContentRules.get();
        shippedRules = readCodec("rules/potion_content.json", PotionContentRules.CODEC);
        PotionContentRules.set(shippedRules);
        swiftness = readCodec("binding/potion/swiftness.json", PotionSpec.CODEC);
        weakness = readCodec("binding/potion/weakness.json", PotionSpec.CODEC);
        potionView = readDecode("binding/container_view/potion.json", ContainerViewSpec::decode);
        record("setup", "rulesFallback=" + shippedRules.fallback()
                + " swiftness=" + swiftness.id() + " weakness=" + weakness.id()
                + " view=" + potionView.id());
    }

    @AfterAll
    static void tearDown() throws IOException {
        PotionContentRules.set(previousRules);
        Path file = Path.of(System.getProperty("user.dir", "."))
                .resolve("build").resolve("h1-wb-g05-potion-fixtures.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    @Test
    void shippedPotionSpecsSeparateGlassShellFromNormalizedMixture() {
        PotionBinding.Composite swiftComposite = PotionBinding.composite(swiftness);
        assertEquals(Optional.of(GLASS_BOTTLE), swiftness.container());
        assertEquals(GLASS_BOTTLE, swiftComposite.container());
        assertEquals(PotionBinding.content(swiftness), swiftComposite.content());
        Map<String, Double> expected = new TreeMap<>(Map.of(WATER_ID, 1.0 / 3.0,
                WART_ID, 1.0 / 3.0, SUGAR_ID, 1.0 / 3.0));
        assertFractions(swiftComposite.content(), expected);
        assertFalse(swiftComposite.content().fractions().containsKey(GLASS_BOTTLE.toString()));
        assertFalse(swiftComposite.content().fractions().containsKey("minecraft:speed"));
        assertEquals(1.0 / 3.0, PotionBinding.concentration(swiftness), EPS);
        PotionBinding.MediumActives formulation = PotionBinding.formulation(swiftness);
        assertFractions(formulation.medium(), new TreeMap<>(Map.of(WATER_ID, 0.5, WART_ID, 0.5)));
        assertFractions(formulation.actives(), new TreeMap<>(Map.of(SUGAR_ID, 1.0)));
        assertEquals(List.of("minecraft:speed"), PotionBinding.predictedEffects(swiftness));
        assertEquals((int) Math.round((1.0 / 3.0) * 8 * shippedRules.arrowDurationScale()),
                PotionBinding.arrowDuration(swiftness));

        PotionBinding.Composite weakComposite = PotionBinding.composite(weakness);
        assertEquals(GLASS_BOTTLE, weakComposite.container());
        assertFractions(weakComposite.content(), new TreeMap<>(Map.of(WATER_ID, 1.0 / 3.0,
                WART_ID, 1.0 / 3.0, EYE_ID, 1.0 / 3.0)));
        assertEquals(List.of("minecraft:poison"), PotionBinding.predictedEffects(weakness));
        assertNotEquals(swiftComposite.content().fractions().keySet(),
                weakComposite.content().fractions().keySet());
        assertEquals(0, Arrays.stream(PotionSpec.class.getRecordComponents())
                .filter(component -> component.getName().equals("color")).count());
        assertTrue(Arrays.stream(PotionBinding.Composite.class.getRecordComponents())
                .noneMatch(component -> component.getName().contains("color")));
        record("g05", "swiftness shell=" + swiftComposite.container()
                + " content=" + swiftComposite.content().fractions()
                + " medium=" + formulation.medium().fractions()
                + " actives=" + formulation.actives().fractions()
                + " concentration=" + PotionBinding.concentration(swiftness)
                + " effects=" + PotionBinding.predictedEffects(swiftness));
        record("g05", "weakness shell=" + weakComposite.container()
                + " content=" + weakComposite.content().fractions()
                + " effects=" + PotionBinding.predictedEffects(weakness));
    }

    @Test
    void shippedRulesAndContainerViewKeepShellAndContentSeparate() throws IOException {
        assertEquals("potion_base", shippedRules.fallback());
        assertEquals("potion_stimulant", PotionContentRules.contentFor(List.of("minecraft:speed")));
        assertEquals("potion_toxic", PotionContentRules.contentFor(List.of("minecraft:poison")));
        assertEquals("potion_medicinal", PotionContentRules.contentFor(List.of("minecraft:regeneration")));
        assertEquals("potion_insulating", PotionContentRules.contentFor(List.of("minecraft:fire_resistance")));
        assertEquals("potion_base", PotionContentRules.contentFor(List.of()));

        Set<String> contents = new LinkedHashSet<>();
        contents.add(shippedRules.fallback());
        contents.addAll(new TreeMap<>(shippedRules.effects()).values());
        for (String name : contents) {
            ContainerContentSpec spec = readDecode(
                    "binding/container_content/" + name + ".json", ContainerContentSpec::decode);
            assertEquals(ResourceLocation.parse("elesora:content/" + name), spec.id());
            assertEquals("LIQUID", spec.phase().name());
            assertFalse(spec.profile().isEmpty());
            record("g05", "contentProfile name=" + name + " id=" + spec.id()
                    + " phase=" + spec.phase() + " profile=" + new TreeMap<>(spec.profile()));
        }

        assertEquals(ResourceLocation.parse("elesora:potion"), potionView.id());
        assertEquals(GLASS_BOTTLE, potionView.shell());
        assertEquals("potion", potionView.reader());
        assertNull(potionView.name());
        Set<String> targets = predicateItemIds(potionView.predicate());
        assertEquals(Set.of("minecraft:potion"), targets);
        assertTrue(potionView.additives().isEmpty());
        var splashView = readDecode("binding/container_view/splash_potion.json", ContainerViewSpec::decode);
        var lingeringView = readDecode("binding/container_view/lingering_potion.json", ContainerViewSpec::decode);
        var gunpowder = ResourceLocation.parse("minecraft:gunpowder");
        var breath = ResourceLocation.parse("minecraft:dragon_breath");
        assertEquals(GLASS_BOTTLE, splashView.shell());
        assertEquals(GLASS_BOTTLE, lingeringView.shell());
        assertEquals(Set.of("minecraft:splash_potion"), predicateItemIds(splashView.predicate()));
        assertEquals(Set.of("minecraft:lingering_potion"), predicateItemIds(lingeringView.predicate()));
        assertEquals(List.of(gunpowder), splashView.additives());
        assertEquals(List.of(gunpowder, breath), lingeringView.additives());
        assertEquals(Set.of(breath), lingeringView.contentOnlyAdditives());
        assertTrue(Arrays.stream(ContainerViewSpec.class.getRecordComponents())
                .noneMatch(component -> component.getName().contains("color")));
        record("g05", "containerView shell=" + potionView.shell()
                + " reader=" + potionView.reader() + " targets=" + targets);
    }

    @Test
    void potionCodecRoundTripKeepsShellStackAndContentSeparate() {
        JsonElement encoded = PotionSpec.CODEC.encodeStart(JsonOps.INSTANCE, swiftness)
                .result().orElseThrow();
        JsonObject object = encoded.getAsJsonObject();
        assertEquals("minecraft:glass_bottle", object.get("container").getAsString());
        assertEquals(3, object.getAsJsonArray("components").size());
        assertFalse(object.has("color"));
        assertFalse(object.has("concentration"));
        PotionSpec decoded = PotionSpec.CODEC.parse(JsonOps.INSTANCE, encoded)
                .result().orElseThrow();
        assertEquals(swiftness, decoded);
        PotionBinding.Composite composite = PotionBinding.composite(decoded);
        assertEquals(GLASS_BOTTLE, composite.container());
        assertFractions(composite.content(), new TreeMap<>(Map.of(WATER_ID, 1.0 / 3.0,
                WART_ID, 1.0 / 3.0, SUGAR_ID, 1.0 / 3.0)));
        String contentKey = PotionContentRules.contentFor(PotionBinding.predictedEffects(decoded));
        assertEquals("potion_stimulant", contentKey);
        assertEquals(Set.of("id", "container", "components", "relation", "arrowCount"),
                recordNames(PotionSpec.class));
        assertEquals(Set.of("container", "content"),
                recordNames(PotionBinding.Composite.class));
        assertNotEquals(composite.container().toString(), contentKey);
        record("g05", "stackRecord item=minecraft:potion count=1 shell=" + composite.container()
                + " content=" + composite.content().fractions()
                + " contentKey=" + contentKey
                + " shellReturn=" + potionView.shell()
                + " ownership=shell+content+returnedShellSeparate");
    }

    @Test
    void sameEffectViewDoesNotCollapseDifferentContentIdentity() {
        PotionSpec alternative = new PotionSpec(ResourceLocation.parse("elesora:alt_energy"),
                Optional.of(GLASS_BOTTLE),
                List.of(component("elesora:solvent", 1, null, WATER_ID),
                        component("elesora:primer", 1, null, WART_ID),
                        component("elesora:functional", 1, "energy", ALT_ID)),
                Optional.empty(), 8);
        assertEquals(PotionBinding.predictedEffects(swiftness),
                PotionBinding.predictedEffects(alternative));
        assertEquals(PotionContentRules.contentFor(List.of("minecraft:speed")),
                PotionContentRules.contentFor(PotionBinding.predictedEffects(alternative)));
        PotionBinding.Composite left = PotionBinding.composite(swiftness);
        PotionBinding.Composite right = PotionBinding.composite(alternative);
        assertEquals(left.container(), right.container());
        assertEquals(left.content().fractionOf(SUGAR_ID), 1.0 / 3.0, EPS);
        assertEquals(right.content().fractionOf(ALT_ID), 1.0 / 3.0, EPS);
        assertEquals(left.content().fractionOf(ALT_ID), 0.0, EPS);
        assertEquals(right.content().fractionOf(SUGAR_ID), 0.0, EPS);
        assertNotEquals(left.content(), right.content());
        assertFalse(left.content().equals(right.content()));
        record("g05", "sameView contentKey=potion_stimulant effects=[minecraft:speed]"
                + " swiftContent=" + left.content().fractions()
                + " altContent=" + right.content().fractions()
                + " sameIdentity=false");
    }

    @Test
    void oneLingeringPotionProjectsEightTippedArrowTargetsWithoutBottle() {
        PotionBinding.Composite bottle = PotionBinding.composite(swiftness);
        PotionSpec arrowSpec = new PotionSpec(swiftness.id(), Optional.empty(),
                swiftness.components(), swiftness.relation(), swiftness.arrowCount());
        assertNull(PotionBinding.composite(arrowSpec).container());
        assertEquals(PotionBinding.content(swiftness), PotionBinding.content(arrowSpec));
        assertTrue(PotionBinding.containerSupport(arrowSpec, id -> Set.of(id)).isEmpty());
        assertEquals(8, arrowSpec.arrowCount());
        assertEquals((int) Math.round(PotionBinding.concentration(arrowSpec) * 8
                        * shippedRules.arrowDurationScale()),
                PotionBinding.arrowDuration(arrowSpec));
        assertEquals(PotionBinding.arrowDuration(swiftness), PotionBinding.arrowDuration(arrowSpec));

        Map<String, Double> input = new TreeMap<>(bottle.content().fractions());
        int targets = arrowSpec.arrowCount();
        Map<String, Double> perTarget = new TreeMap<>();
        for (Map.Entry<String, Double> entry : input.entrySet()) {
            perTarget.put(entry.getKey(), entry.getValue() / targets);
        }
        Map<String, Double> allocated = new TreeMap<>();
        for (int i = 0; i < targets; i++) {
            for (Map.Entry<String, Double> entry : perTarget.entrySet()) {
                allocated.merge(entry.getKey(), entry.getValue(), Double::sum);
            }
        }
        Map<String, Double> remainder = new TreeMap<>();
        for (Map.Entry<String, Double> entry : input.entrySet()) {
            double left = entry.getValue() - allocated.getOrDefault(entry.getKey(), 0.0);
            if (Math.abs(left) > EPS) {
                remainder.put(entry.getKey(), left);
            }
        }
        assertTrue(remainder.isEmpty());
        assertFractions(new Bundle(allocated), input);
        assertFractions(new Bundle(perTarget), new TreeMap<>(Map.of(WATER_ID, 1.0 / 24.0,
                WART_ID, 1.0 / 24.0, SUGAR_ID, 1.0 / 24.0)));
        record("g06", "arrowLedger input=" + input + " targets=" + targets
                + " perTarget=" + perTarget + " allocated=" + allocated
                + " remainder=" + remainder + " bottleShellForArrow=null"
                + " fixtureOnly=true");
    }

    @Test
    void oneDoseProjectsToSingleBottleWithoutSplitOrRemainder() {
        PotionBinding.Composite target = PotionBinding.composite(swiftness);
        Map<String, Double> input = new TreeMap<>(Map.of(WATER_ID, 1.0 / 3.0,
                WART_ID, 1.0 / 3.0, SUGAR_ID, 1.0 / 3.0));
        Map<String, Double> targetContent = new TreeMap<>(target.content().fractions());
        Map<String, Double> remainder = new TreeMap<>();
        for (Map.Entry<String, Double> entry : input.entrySet()) {
            double left = entry.getValue() - targetContent.getOrDefault(entry.getKey(), 0.0);
            if (Math.abs(left) > EPS) {
                remainder.put(entry.getKey(), left);
            }
        }
        assertEquals(GLASS_BOTTLE, target.container());
        assertEquals(input, targetContent);
        assertTrue(remainder.isEmpty());
        assertFractions(target.content(), input);
        record("g06", "singleBottle input=" + input + " targets=1 targetContent=" + targetContent
                + " remainder=" + remainder + " shell=" + target.container()
                + " fixtureOnly=true");
    }

    private static PotionSpec.Component component(String role, int parts, String tag, String ingredient) {
        return new PotionSpec.Component(role, parts, tag, ResourceLocation.parse(ingredient));
    }

    private static Set<String> recordNames(Class<?> type) {
        Set<String> names = new LinkedHashSet<>();
        for (var component : type.getRecordComponents()) {
            names.add(component.getName());
        }
        return names;
    }

    private static Set<String> predicateItemIds(JsonElement predicate) {
        Set<String> ids = new LinkedHashSet<>();
        collectItemIds(predicate, ids);
        return ids;
    }

    private static void collectItemIds(JsonElement element, Set<String> ids) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                collectItemIds(child, ids);
            }
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }
        JsonObject object = element.getAsJsonObject();
        if ("elesora:item_id".equals(object.has("condition")
                ? object.get("condition").getAsString() : "") && object.has("id")) {
            ids.add(object.get("id").getAsString());
        }
        if (object.has("terms")) {
            collectItemIds(object.get("terms"), ids);
        }
        if (object.has("term")) {
            collectItemIds(object.get("term"), ids);
        }
    }

    private static void assertFractions(Bundle actual, Map<String, Double> expected) {
        assertFractions(actual.fractions(), expected);
    }

    private static void assertFractions(Map<String, Double> actual, Map<String, Double> expected) {
        assertEquals(expected.keySet(), actual.keySet());
        double expectedSum = 0.0;
        double actualSum = 0.0;
        for (Map.Entry<String, Double> entry : expected.entrySet()) {
            double value = actual.getOrDefault(entry.getKey(), 0.0);
            assertEquals(entry.getValue(), value, EPS, entry.getKey());
            expectedSum += entry.getValue();
            actualSum += value;
        }
        if (expectedSum != 0.0) {
            assertEquals(expectedSum, actualSum, 1.0e-9);
        }
    }

    private static void record(String task, String line) {
        String text = task + " | " + line;
        LINES.add(text);
        System.out.println("[H1-WB-" + task.toUpperCase() + "] " + line);
    }

    private static JsonElement readJson(String path) throws IOException {
        String resource = "/data/elesora/" + path;
        try (InputStream stream = H1WbPotionOwnershipTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, "missing resource " + resource);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
    }

    private static <T> T readCodec(String path, Codec<T> codec) throws IOException {
        return codec.parse(JsonOps.INSTANCE, readJson(path)).result().orElseThrow();
    }

    private static <T> T readDecode(String path, Function<JsonElement, DataResult<T>> decoder)
            throws IOException {
        return decoder.apply(readJson(path)).result().orElseThrow();
    }
}
