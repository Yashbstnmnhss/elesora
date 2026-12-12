package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

class NumberProviderTest {
    private static final ResourceLocation CONTEXT = ResourceLocation.fromNamespaceAndPath("elesora", "test");

    @AfterEach
    void clear() {
        NumberProviders.clear();
    }

    @Test
    void arithmeticResolves() {
        NumberProvider provider = NumberProvider.of(JsonParser.parseString("""
                { "type": "add", "inputs": [2, { "type": "mul", "inputs": [3, 4] }] }
                """));
        assertEquals(14.0, provider.resolve(CONTEXT, "test"));
    }

    @Test
    void referenceResolvesThroughCounts() {
        ResourceLocation planks = ResourceLocation.fromNamespaceAndPath("elesora", "counts/planks_per_log");
        NumberProviders.set(Map.of(), Map.of(planks, NumberProvider.of(JsonParser.parseString("4"))));
        NumberProvider provider = NumberProvider.of(JsonParser.parseString("""
                { "type": "mul", "inputs": [2, "elesora:counts/planks_per_log"] }
                """));
        assertEquals(8.0, provider.resolve(CONTEXT, "test"));
    }

    @Test
    void uniformIsDeterministicAndInRange() {
        NumberProvider provider = NumberProvider.of(JsonParser.parseString("""
                { "type": "uniform", "min": 0.85, "max": 1.15, "salt": "mass" }
                """));
        double first = provider.resolve(CONTEXT, "mass");
        double second = provider.resolve(CONTEXT, "mass");
        assertEquals(first, second);
        assertTrue(first >= 0.85 && first <= 1.15);
    }

    @Test
    void predicateCompositionUsesVanillaShape() {
        JsonElement all = JsonParser.parseString("""
                { "type": "minecraft:all_of", "terms": [
                    { "type": "elesora:item_id", "id": "minecraft:barrel" },
                    { "type": "minecraft:inverted", "term": { "type": "elesora:item_id", "id": "minecraft:furnace" } }
                ] }
                """);
        assertTrue(Predicates.test(all, ResourceLocation.parse("minecraft:barrel")));
        assertFalse(Predicates.test(all, ResourceLocation.parse("minecraft:furnace")));
    }
}
