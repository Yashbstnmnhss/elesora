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
    void constantAndReferenceResolve() {
        ResourceLocation planks = ResourceLocation.fromNamespaceAndPath("elesora", "counts/planks_per_log");
        NumberProviders.set(Map.of(), Map.of(planks, NumberProvider.of(JsonParser.parseString("4"))));
        assertEquals(3.0, NumberProvider.of(JsonParser.parseString("3")).resolve(CONTEXT, "test"));
        assertEquals(4.0, NumberProvider.of(JsonParser.parseString("\"elesora:counts/planks_per_log\""))
                .resolve(CONTEXT, "test"));
        assertEquals(4.0, NumberProvider.of(JsonParser.parseString(
                        "{\"type\":\"ref\",\"id\":\"elesora:counts/planks_per_log\"}"))
                .resolve(CONTEXT, "test"));
        assertEquals(2.0, NumberProvider.of(JsonParser.parseString("{\"type\":\"constant\",\"value\":2}"))
                .resolve(CONTEXT, "test"));
    }

    @Test
    void predicateCompositionUsesVanillaShape() {
        JsonElement all = JsonParser.parseString("""
                { "condition": "minecraft:all_of", "terms": [
                    { "condition": "elesora:item_id", "id": "minecraft:barrel" },
                    { "condition": "minecraft:inverted", "term": { "condition": "elesora:item_id", "id": "minecraft:furnace" } }
                ] }
                """);
        assertTrue(Predicates.test(all, ResourceLocation.parse("minecraft:barrel")));
        assertFalse(Predicates.test(all, ResourceLocation.parse("minecraft:furnace")));
    }
}
