package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

class PredicatesTest {
    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    @Test
    void referenceResolvesVanillaStyle() {
        Predicates.setNamed(Map.of(
                ResourceLocation.parse("elesora:stone"),
                json("{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}"),
                ResourceLocation.parse("elesora:not_stone"),
                json("{\"condition\":\"minecraft:inverted\","
                        + "\"term\":{\"condition\":\"minecraft:reference\",\"name\":\"elesora:stone\"}}")));
        ResourceLocation stone = ResourceLocation.parse("minecraft:stone");
        ResourceLocation dirt = ResourceLocation.parse("minecraft:dirt");
        assertTrue(Predicates.test(json("\"elesora:stone\""), stone));
        assertFalse(Predicates.test(json("\"elesora:stone\""), dirt));
        assertTrue(Predicates.test(
                json("{\"condition\":\"minecraft:reference\",\"name\":\"elesora:not_stone\"}"), dirt));
        assertFalse(Predicates.test(
                json("{\"condition\":\"minecraft:reference\",\"name\":\"elesora:missing\"}"), dirt));
    }

    @Test
    void combinatorsUseReferences() {
        Predicates.setNamed(Map.of(
                ResourceLocation.parse("elesora:stone"),
                json("{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:stone\"}")));
        JsonElement any = json("{\"condition\":\"minecraft:any_of\",\"terms\":["
                + "{\"condition\":\"minecraft:reference\",\"name\":\"elesora:stone\"},"
                + "{\"condition\":\"elesora:item_id\",\"id\":\"minecraft:dirt\"}]}");
        assertTrue(Predicates.test(any, ResourceLocation.parse("minecraft:stone")));
        assertTrue(Predicates.test(any, ResourceLocation.parse("minecraft:dirt")));
        assertFalse(Predicates.test(any, ResourceLocation.parse("minecraft:sand")));
    }

    @Test
    void cyclesTerminate() {
        Predicates.setNamed(Map.of(
                ResourceLocation.parse("elesora:a"),
                json("{\"condition\":\"minecraft:reference\",\"name\":\"elesora:b\"}"),
                ResourceLocation.parse("elesora:b"),
                json("{\"condition\":\"minecraft:reference\",\"name\":\"elesora:a\"}")));
        assertFalse(Predicates.test(
                json("{\"condition\":\"minecraft:reference\",\"name\":\"elesora:a\"}"),
                ResourceLocation.parse("minecraft:stone")));
    }
}
