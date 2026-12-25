package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PotionBindingTest {
    private static final Map<String, Set<String>> SUPPORT = Map.of(
            "elesora:bottle", Set.of("shell"),
            "elesora:water", Set.of("A"),
            "elesora:wart", Set.of("B"),
            "elesora:sugar", Set.of("C"),
            "elesora:awkward", Set.of("A", "B"),
            "elesora:spider_eye", Set.of("D"));
    private static final Function<String, Set<String>> SUPPORT_OF =
            id -> SUPPORT.getOrDefault(id, Set.of());

    @BeforeEach
    void setUp() {
        PotionContentRules.set(new PotionContentRules("potion_base", Map.of(),
                Map.of("energy", "minecraft:speed", "toxic", "minecraft:poison"),
                List.of("elesora:functional", "elesora:concentrator"), 20.0));
    }

    @AfterEach
    void reset() {
        PotionContentRules.set(PotionContentRules.DEFAULT);
        PotionBinding.Holder.clear();
    }

    @Test
    void shippedBindingDecodes() throws Exception {
        try (InputStream stream = getClass()
                .getResourceAsStream("/data/elesora/binding/potion/swiftness.json")) {
            assertNotNull(stream);
            JsonElement json = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            PotionSpec spec = PotionSpec.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            assertEquals(ResourceLocation.parse("minecraft:swiftness"), spec.id());
            assertEquals(3, spec.components().size());
            assertEquals(List.of("minecraft:speed"), PotionBinding.predictedEffects(spec));
        }
    }

    @Test
    void compositeSeparatesContainerFromMixtureContent() {
        PotionBinding.Composite composite = PotionBinding.composite(swiftness(1));
        assertEquals(ResourceLocation.parse("elesora:bottle"), composite.container());
        assertEquals(3, composite.content().fractions().size());
        assertEquals(1.0, composite.content().fractions().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(composite.content().fractionOf("elesora:sugar"),
                PotionBinding.composite(swiftness(2)).content().fractionOf("elesora:sugar"), 1e-12);
        assertEquals(composite.container(), PotionBinding.composite(swiftness(2)).container());
    }

    @Test
    void partsNormalizeWithoutDrift() {
        PotionSpec base = swiftness(1);
        PotionSpec doubled = swiftness(2);
        Bundle left = PotionBinding.content(base);
        Bundle right = PotionBinding.content(doubled);
        assertEquals(left.fractions().keySet(), right.fractions().keySet());
        for (String key : left.fractions().keySet()) {
            assertEquals(left.fractionOf(key), right.fractionOf(key), 1e-12);
            assertEquals(1.0 / 3, left.fractionOf(key), 1e-12);
        }
    }

    @Test
    void concentrationIsDerivedFromPartsAndNeverStored() {
        assertEquals(PotionBinding.concentration(swiftness(1)),
                PotionBinding.concentration(swiftness(2)), 1e-12);
        assertEquals(1.0 / 3, PotionBinding.concentration(swiftness(1)), 1e-12);
        assertTrue(Arrays.stream(PotionSpec.class.getRecordComponents())
                .noneMatch(component -> component.getName().equals("concentration")));
        assertTrue(Arrays.stream(PotionBinding.Composite.class.getRecordComponents())
                .noneMatch(component -> component.getName().equals("concentration")));
    }

    @Test
    void conservationSupportIsAuditable() {
        PotionBinding.Conservation good = PotionBinding.conservation(swiftness(1), SUPPORT_OF);
        assertEquals(Set.of("shell", "A", "B", "C"), good.itemSupport());
        assertEquals(Set.of("A", "B", "C"), good.mixtureSupport());
        assertEquals(Set.of("A", "B", "C"), good.ingredientSupport());
        assertTrue(good.contained());
        assertTrue(good.itemSupport().containsAll(PotionBinding.containerSupport(swiftness(1), SUPPORT_OF)));
        assertTrue(good.report().contains("contained=true"));

        PotionSpec stray = new PotionSpec(swiftness(1).id(), swiftness(1).container(),
                List.of(component("elesora:solvent", 1, null, "elesora:water"),
                        component("elesora:primer", 1, null, "elesora:wart"),
                        component("elesora:functional", 1, "energy", "elesora:spider_eye")),
                swiftness(1).relation(), 8);
        PotionBinding.Conservation bad = PotionBinding.conservation(stray, SUPPORT_OF);
        assertFalse(bad.contained());
        assertTrue(bad.mixtureSupport().contains("D"));
        assertFalse(bad.ingredientSupport().contains("D"));
    }

    @Test
    void inversionReplacesFunctionalComponentWithoutMarker() {
        PotionSpec inverted = new PotionSpec(ResourceLocation.parse("elesora:swiftness"),
                Optional.of(ResourceLocation.parse("elesora:bottle")),
                List.of(component("elesora:solvent", 1, null, "elesora:water"),
                        component("elesora:primer", 1, null, "elesora:wart"),
                        component("elesora:functional", 1, "energy", "elesora:sugar")),
                Optional.of(new PotionSpec.Relation("invert", ResourceLocation.parse("elesora:swiftness"),
                        ResourceLocation.parse("elesora:spider_eye"), ResourceLocation.parse("elesora:weakness"),
                        Optional.of(component("elesora:functional", 1, "toxic", "elesora:spider_eye")))), 8);
        PotionSpec result = PotionBinding.invert(inverted);
        assertTrue(result.components().stream()
                .anyMatch(component -> component.ingredient().toString().equals("elesora:spider_eye")));
        assertFalse(result.components().stream()
                .anyMatch(component -> component.ingredient().toString().equals("elesora:sugar")));
        JsonObject encoded = PotionSpec.CODEC.encodeStart(JsonOps.INSTANCE, result)
                .result().orElseThrow().getAsJsonObject();
        assertFalse(encoded.has("inverted"));
        assertTrue(Arrays.stream(PotionSpec.class.getRecordComponents())
                .noneMatch(component -> component.getName().equals("inverted")));
    }

    @Test
    void effectWarningsAreNonRejecting() {
        assertEquals(List.of("minecraft:speed"), PotionBinding.predictedEffects(swiftness(1)));
        assertTrue(PotionBinding.effectWarnings(swiftness(1), Set.of("minecraft:speed")).isEmpty());
        assertTrue(PotionBinding.effectWarnings(swiftness(1), Set.of()).stream()
                .anyMatch(warning -> warning.contains("minecraft:speed")));

        PotionSpec unknown = new PotionSpec(ResourceLocation.parse("elesora:unknown"), swiftness(1).container(),
                List.of(component("elesora:functional", 1, "mystery", "elesora:sugar")),
                swiftness(1).relation(), 8);
        assertEquals(List.of("unmapped functional tag: mystery"),
                PotionBinding.effectWarnings(unknown, Set.of()));

        PotionBinding.Holder.set(List.of(swiftness(1), unknown));
        assertEquals(2, PotionBinding.Holder.size());
        assertFalse(PotionBinding.consistencyWarnings(Set.of()).isEmpty());
    }

    @Test
    void tooltipSummaryDefaultsToPartsOnlyOnShift() {
        String summary = PotionBinding.tooltip(swiftness(1), false);
        assertFalse(summary.contains("fraction="));
        assertTrue(summary.contains("components=3"));
        String shift = PotionBinding.tooltip(swiftness(1), true);
        assertTrue(shift.contains("parts=1"));
        assertTrue(shift.contains("fraction=0.33"));
    }

    @Test
    void formulationProjectsMediumAndActivesWithoutNewIdentity() {
        PotionBinding.MediumActives view = PotionBinding.formulation(swiftness(1));
        assertEquals(2, view.medium().fractions().size());
        assertEquals(1, view.actives().fractions().size());
        assertEquals(1.0, view.medium().fractions().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(1.0, view.actives().fractions().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
    }

    @Test
    void formulationUsesEachComponentsPartsWithinItsOwnRole() {
        var a = ResourceLocation.fromNamespaceAndPath("test", "a");
        var b = ResourceLocation.fromNamespaceAndPath("test", "b");
        var c = ResourceLocation.fromNamespaceAndPath("test", "c");
        var spec = new PotionSpec(ResourceLocation.fromNamespaceAndPath("test", "potion"),
                Optional.empty(), List.of(
                new PotionSpec.Component("medium", 1, Optional.empty(), a),
                new PotionSpec.Component("medium", 2, Optional.empty(), a),
                new PotionSpec.Component("medium", 3, Optional.empty(), b),
                new PotionSpec.Component("elesora:functional", 4, Optional.empty(), a),
                new PotionSpec.Component("elesora:functional", 4, Optional.empty(), c)),
                Optional.empty(), 8);

        PotionBinding.MediumActives view = PotionBinding.formulation(spec);

        assertEquals(0.5, view.medium().fractionOf("test:a"), 1e-9);
        assertEquals(0.5, view.medium().fractionOf("test:b"), 1e-9);
        assertEquals(0.5, view.actives().fractionOf("test:a"), 1e-9);
        assertEquals(0.5, view.actives().fractionOf("test:c"), 1e-9);
    }

    @Test
    void arrowDurationComesFromNormalizedParts() {
        assertEquals(PotionBinding.arrowDuration(swiftness(1)),
                PotionBinding.arrowDuration(swiftness(2)));
        assertEquals((int) Math.round(PotionBinding.concentration(swiftness(1)) * 8 * 20.0),
                PotionBinding.arrowDuration(swiftness(1)));
        PotionSpec longer = new PotionSpec(swiftness(1).id(), swiftness(1).container(),
                swiftness(1).components(), swiftness(1).relation(), 16);
        assertTrue(PotionBinding.arrowDuration(longer) > PotionBinding.arrowDuration(swiftness(1)));
    }

    private static PotionSpec swiftness(int scale) {
        return new PotionSpec(ResourceLocation.parse("elesora:swiftness"),
                Optional.of(ResourceLocation.parse("elesora:bottle")),
                List.of(component("elesora:solvent", scale, null, "elesora:water"),
                        component("elesora:primer", scale, null, "elesora:wart"),
                        component("elesora:functional", scale, "energy", "elesora:sugar")),
                Optional.of(new PotionSpec.Relation("brew", ResourceLocation.parse("elesora:awkward"),
                        ResourceLocation.parse("elesora:sugar"), ResourceLocation.parse("elesora:swiftness"),
                        Optional.empty())), 8);
    }

    private static PotionSpec.Component component(String role, int parts, String tag, String ingredient) {
        return new PotionSpec.Component(role, parts, tag, ResourceLocation.parse(ingredient));
    }
}
