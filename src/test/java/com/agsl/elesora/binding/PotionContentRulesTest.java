package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

class PotionContentRulesTest {
    @AfterEach
    void reset() {
        PotionContentRules.set(PotionContentRules.DEFAULT);
    }

    @Test
    void shippedTableMapsEffects() throws Exception {
        try (InputStream stream = getClass()
                .getResourceAsStream("/data/elesora/rules/potion_content.json")) {
            assertNotNull(stream);
            var json = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            PotionContentRules rules = PotionContentRules.CODEC.parse(JsonOps.INSTANCE, json)
                    .result().orElseThrow();
            assertEquals("potion_base", rules.fallback());
            assertEquals("potion_toxic", rules.effects().get("minecraft:poison"));
            assertEquals("potion_medicinal", rules.effects().get("minecraft:regeneration"));
            assertEquals("potion_insulating", rules.effects().get("minecraft:fire_resistance"));
            assertEquals("potion_stimulant", rules.effects().get("minecraft:speed"));
        }
    }

    @Test
    void effectSelectionIsDeterministic() {
        PotionContentRules.set(new PotionContentRules("potion_base", Map.of(
                "minecraft:poison", "potion_toxic",
                "minecraft:regeneration", "potion_medicinal")));
        assertEquals("potion_medicinal",
                PotionContentRules.contentFor(List.of("minecraft:regeneration")));
        assertEquals("potion_toxic",
                PotionContentRules.contentFor(List.of("minecraft:poison", "minecraft:regeneration")));
        assertEquals("potion_base",
                PotionContentRules.contentFor(List.of("minecraft:speed")));
    }
}
