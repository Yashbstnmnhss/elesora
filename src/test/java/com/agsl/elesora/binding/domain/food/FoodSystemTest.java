package com.agsl.elesora.binding.domain.food;

import com.agsl.elesora.binding.GeneratedSources;
import com.agsl.elesora.binding.GeneratedSpec;
import com.agsl.elesora.binding.NumberProvider;
import com.agsl.elesora.binding.NumberProviders;
import com.agsl.elesora.binding.Primitive;
import com.agsl.elesora.binding.RecipeGraph;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoodSystemTest {
    private static final ResourceLocation CONTEXT = ResourceLocation.parse("elesora:test");

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("test", path);
    }

    private static FoodObservable observable(ResourceLocation container, String... effects) {
        List<String> ids = new ArrayList<>();
        List<Float> weights = new ArrayList<>();
        for (String effect : effects) {
            ids.add(effect);
            weights.add(1.0f);
        }
        return FoodObservable.of(4, 1.2, ids, weights, container, false).orElseThrow();
    }

    @AfterEach
    void clear() {
        FoodSystem.clear();
        NumberProviders.clear();
    }

    @Test
    void generatedFoodSourceDeclaresCurrentVersion() throws IOException {
        Path file = Path.of("src/main/resources/data/elesora/binding/generated/item_food.json");
        Assumptions.assumeTrue(Files.isRegularFile(file), "datapack file not available from " + Path.of(".").toAbsolutePath());
        GeneratedSpec spec = GeneratedSpec.decode(JsonParser.parseString(
                Files.readString(file, StandardCharsets.UTF_8))).getOrThrow();
        assertEquals(1, spec.version());
        assertEquals("item/food", spec.source());
        assertEquals("elesora:food", spec.type());
        assertTrue(spec.mismatchWarning().isEmpty());
    }

    @Test
    void generatedValuesCarryNutritionAndSaturationAndYieldToOverrides() {
        ResourceLocation food = id("apple");
        ResourceLocation nutrition = ResourceLocation.parse("elesora:values/food_nutrition/test/apple");
        ResourceLocation saturation = ResourceLocation.parse("elesora:values/food_saturation/test/apple");
        Map<ResourceLocation, NumberProvider> generated =
                GeneratedSources.foodValues(Map.of(food, observable(null)), Map.of());
        assertEquals(4.0, generated.get(nutrition).resolve(CONTEXT, "food"));
        assertEquals(1.2, generated.get(saturation).resolve(CONTEXT, "food"));

        ResourceLocation override = ResourceLocation.parse("elesora:values/food_saturation/test/apple");
        Map<ResourceLocation, NumberProvider> json = Map.of(override,
                NumberProvider.of(JsonParser.parseString("2.5")));
        Map<ResourceLocation, NumberProvider> merged = GeneratedSources.foodValues(
                Map.of(food, observable(null)), json);
        assertFalse(merged.containsKey(override));
        assertTrue(merged.containsKey(nutrition));
    }

    @Test
    void nutritionAndSaturationResolveAsObservableValues() {
        ResourceLocation food = id("apple");
        NumberProviders.set(GeneratedSources.foodValues(Map.of(food, observable(null)), Map.of()), Map.of());
        assertEquals(4, FoodSystem.nutrition(food));
        assertEquals(1.2, FoodSystem.saturation(food));
        assertEquals(0.0, FoodSystem.saturation(id("unknown")));
    }

    @Test
    void effectsKeepProbabilityAsWeight() {
        FoodObservable observable = FoodObservable.of(4, 1.2,
                List.of("minecraft:regeneration", "minecraft:poison"), List.of(0.25f, 1.0f), null, false)
                .orElseThrow();
        assertEquals(List.of(
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:poison"), 1.0f),
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:regeneration"), 0.25f)),
                observable.effects());
    }

    @Test
    void blockFoodsAreExcludedFromFoodSystem() {
        assertTrue(FoodObservable.of(4, 1.2, List.of(), List.of(), null, true).isEmpty());
        assertTrue(FoodObservable.of(4, 1.2, List.of(), List.of(), null, false).isPresent());
    }

    @Test
    void contentReturnsShellAndContainerMustBeInSupport() {
        ResourceLocation food = id("stew");
        ResourceLocation bowl = id("bowl");
        FoodSystem.setObservables(Map.of(food, observable(bowl)));
        FoodSystem.Content content = FoodSystem.content(food);
        assertEquals(Primitive.Kind.CONTENT, content.kind());
        assertEquals(bowl, content.shell());
        assertEquals(food.getPath(), content.content());
        assertNull(FoodSystem.content(id("apple")));

        ResourceLocation raw = id("raw_stew");
        RecipeGraph.Edge smelting = new RecipeGraph.Edge(food, "minecraft:smelting", 1,
                List.of(new RecipeGraph.Slot(List.of(raw, bowl))), false, null);
        assertTrue(FoodSystem.containerInSupport(List.of(smelting), bowl));
        assertFalse(FoodSystem.containerInSupport(List.of(smelting), id("bucket")));
    }

    @Test
    void cookingChangesCompositionAsStateNotVariant() {
        ResourceLocation food = id("cooked_stew");
        ResourceLocation raw = id("raw_stew");
        RecipeGraph.Edge smelting = new RecipeGraph.Edge(food, "minecraft:smelting", 1,
                List.of(new RecipeGraph.Slot(List.of(raw))), false, null);
        RecipeGraph.Edge crafting = new RecipeGraph.Edge(food, "minecraft:crafting_shaped", 1,
                List.of(new RecipeGraph.Slot(List.of(raw))), false, null);
        FoodSystem.Cooking cooking = FoodSystem.cooking(List.of(smelting));
        assertNull(FoodSystem.cooking(List.of(crafting, smelting)));
        assertEquals(Primitive.Kind.STATE, cooking.kind());
        assertNotEquals(Primitive.Kind.VARIANT, cooking.kind());
        assertEquals(raw, cooking.base());
        assertNull(FoodSystem.cooking(List.of(crafting)));
    }

    @Test
    void foodOverrideParsesDocumentedDatapackExample() throws IOException {
        Path file = Path.of("src/main/resources/data/elesora/binding/food/overrides/minecraft/golden_apple.json");
        Assumptions.assumeTrue(Files.isRegularFile(file),
                "datapack file not available from " + Path.of(".").toAbsolutePath());
        FoodOverrideSpec spec = FoodOverrideSpec.decode(JsonParser.parseString(
                Files.readString(file, StandardCharsets.UTF_8))).getOrThrow();
        assertEquals(ResourceLocation.parse("minecraft:golden_apple"), spec.id());
        assertEquals(4, spec.nutrition());
        assertEquals(1.2, spec.saturation());
        assertEquals(List.of(
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:absorption"), 1.0f),
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:regeneration"), 1.0f)),
                spec.effects());
    }

    @Test
    void foodOverrideFallsBackToPathIdAndRejectsInvalidBounds() {
        FoodOverrideSpec spec = FoodOverrideSpec.decode(JsonParser.parseString("{\"nutrition\": 6}"),
                id("modded_food")).getOrThrow();
        assertEquals(id("modded_food"), spec.id());
        assertEquals(6, spec.nutrition());
        assertNull(spec.saturation());
        assertNull(spec.effects());
        assertTrue(FoodOverrideSpec.decode(JsonParser.parseString("{\"id\":\"test:x\",\"nutrition\":21}"))
                .error().isPresent());
        assertTrue(FoodOverrideSpec.decode(JsonParser.parseString("{\"id\":\"test:x\",\"saturation\":-1.0}"))
                .error().isPresent());
        assertTrue(FoodOverrideSpec.decode(JsonParser.parseString("{\"id\":\"test:x\",\"effects\":\"bad\"}"))
                .error().isPresent());
    }

    @Test
    void foodOverrideEffectsKeepProbabilityAndOrderDeterministically() {
        FoodOverrideSpec spec = FoodOverrideSpec.decode(JsonParser.parseString("""
                { "id": "test:special", "saturation": 3.5,
                  "effects": ["minecraft:regeneration", "minecraft:poison",
                              { "effect": "minecraft:absorption", "probability": 0.25 }] }
                """)).getOrThrow();
        assertEquals(List.of(
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:absorption"), 0.25f),
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:poison"), 1.0f),
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:regeneration"), 1.0f)),
                spec.effects());
    }

    @Test
    void foodOverrideReplacesOnlySuppliedRuntimeComponents() {
        ResourceLocation food = id("stew");
        ResourceLocation bowl = id("bowl");
        FoodObservable base = FoodObservable.of(4, 1.2,
                List.of("minecraft:poison"), List.of(0.5f), bowl, false).orElseThrow();

        FoodOverrideSpec nutrition = FoodOverrideSpec.decode(JsonParser.parseString(
                "{\"id\":\"test:stew\",\"nutrition\":6}")).getOrThrow();
        FoodObservable merged = nutrition.apply(base);
        assertEquals(6, merged.nutrition());
        assertEquals(1.2, merged.saturation());
        assertEquals(base.effects(), merged.effects());
        assertEquals(bowl, merged.returnedContainer());

        FoodOverrideSpec effects = FoodOverrideSpec.decode(JsonParser.parseString(
                "{\"id\":\"test:stew\",\"effects\":[\"minecraft:regeneration\",\"minecraft:absorption\"]}"))
                .getOrThrow();
        FoodObservable replaced = effects.apply(base);
        assertEquals(4, replaced.nutrition());
        assertEquals(1.2, replaced.saturation());
        assertEquals(List.of(
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:absorption"), 1.0f),
                new FoodObservable.Effect(ResourceLocation.parse("minecraft:regeneration"), 1.0f)),
                replaced.effects());
        assertEquals(bowl, replaced.returnedContainer());

        FoodOverrideSpec created = FoodOverrideSpec.decode(JsonParser.parseString(
                "{\"id\":\"test:special\",\"nutrition\":5,\"saturation\":2.0,"
                        + "\"effects\":[\"otherwise:custom\"]}")).getOrThrow();
        FoodObservable standalone = created.apply(null);
        assertEquals(5, standalone.nutrition());
        assertEquals(2.0, standalone.saturation());
        assertEquals(List.of(new FoodObservable.Effect(
                ResourceLocation.parse("otherwise:custom"), 1.0f)), standalone.effects());
        assertNull(standalone.returnedContainer());
    }

    @Test
    void foodOverridesMergeWithGeneratedAndOverrideYields() {
        ResourceLocation apple = id("apple");
        ResourceLocation special = id("special");
        FoodObservable generated = observable(id("bowl"));
        FoodOverrideSpec override = FoodOverrideSpec.decode(JsonParser.parseString(
                "{\"id\":\"test:special\",\"nutrition\":7,\"saturation\":3.0}")).getOrThrow();
        Map<ResourceLocation, FoodOverrideSpec> overrides =
                FoodOverrides.index(List.of(override));
        Map<ResourceLocation, FoodObservable> merged =
                FoodOverrides.apply(Map.of(apple, generated), overrides);
        assertEquals(generated, merged.get(apple));
        assertEquals(7, merged.get(special).nutrition());
        assertEquals(3.0, merged.get(special).saturation());

        NumberProviders.set(GeneratedSources.foodValues(merged, Map.of()), Map.of());
        assertEquals(7, FoodSystem.nutrition(special));
        assertEquals(3.0, FoodSystem.saturation(special));
    }

    @Test
    void foodAuditReportsCountsAndCoverage() {
        ResourceLocation generated = id("apple");
        ResourceLocation overridden = id("special");
        ResourceLocation missing = id("missing");
        FoodObservable bowlFood = observable(id("bowl"));
        FoodOverrideSpec override = FoodOverrideSpec.decode(JsonParser.parseString(
                "{\"id\":\"test:special\",\"nutrition\":5}")).getOrThrow();
        Map<ResourceLocation, FoodOverrideSpec> overrides =
                FoodOverrides.index(List.of(override));
        Map<ResourceLocation, FoodObservable> foods =
                FoodOverrides.apply(Map.of(generated, bowlFood), overrides);
        FoodSystem.setObservables(foods);
        FoodSystem.setOverrides(overrides);
        assertEquals(1, FoodSystem.overrideCount());
        assertEquals(override, FoodSystem.overrides().get(overridden));

        FoodAudit.Report report = FoodAudit.audit(FoodSystem.observables(),
                FoodSystem.overrides(), List.of(generated, overridden, missing));
        assertEquals(2, report.edible());
        assertEquals(1, report.contents());
        assertEquals(1, report.overrides());
        assertEquals(List.of(missing), report.missing());
        assertFalse(report.covered());
        assertEquals("binding food: 2 edible, 1 contents, 1 overrides", report.line());

        FoodAudit.Report covered = FoodAudit.audit(FoodSystem.observables(),
                FoodSystem.overrides(), List.of(generated, overridden));
        assertTrue(covered.covered());
        assertEquals(List.of(), covered.missing());
    }

    @Test
    void toxicAndAntidoteTagsAntagonize() {
        assertTrue(FoodSystem.responses(observable(null, "minecraft:poison"))
                .getOrDefault("poison", 0.0) > 0.0);
        assertTrue(FoodSystem.responses(observable(null, "elesora:antidote"))
                .getOrDefault("antidote", 0.0) > 0.0);
        FoodObservable both = FoodObservable.of(4, 1.2,
                List.of("minecraft:poison", "elesora:antidote"), List.of(1.0f, 1.0f), null, false)
                .orElseThrow();
        assertEquals(0.0, FoodSystem.responses(both).getOrDefault("poison", 0.0));
    }
}
