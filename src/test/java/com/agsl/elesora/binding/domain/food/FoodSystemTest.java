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
        FoodSystem.Cooking cooking = FoodSystem.cooking(List.of(crafting, smelting));
        assertEquals(Primitive.Kind.STATE, cooking.kind());
        assertNotEquals(Primitive.Kind.VARIANT, cooking.kind());
        assertEquals(raw, cooking.base());
        assertNull(FoodSystem.cooking(List.of(crafting)));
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
