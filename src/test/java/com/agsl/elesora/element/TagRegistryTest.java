package com.agsl.elesora.substance.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.util.GsonHelper;

class TagRegistryTest {
    @Test
    void tagsResourceParses() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/data/elesora/rules/tags.json")) {
            assertNotNull(stream);
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            TagRules rules = TagRules.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            assertEquals(10, rules.tags().size());
            for (TagDefinition definition : rules.tags()) {
                for (String effect : definition.effects().keySet()) {
                    assertTrue(TermRegistryLike.has(effect), () -> "unregistered effect: " + effect);
                }
            }
        }
    }

    @Test
    void antagonismRemovesEffect() {
        Map<String, Double> toxicOnly = TagRegistry.resolveEffects(List.of("toxic"));
        assertEquals(1.0, toxicOnly.getOrDefault("poison", 0.0));
        Map<String, Double> both = TagRegistry.resolveEffects(List.of("toxic", "antidote"));
        assertEquals(0.0, both.getOrDefault("poison", 0.0));
    }

    @Test
    void synergyAddsEffect() {
        Map<String, Double> effects = TagRegistry.resolveEffects(List.of("toxic", "volatile"));
        assertEquals(1.5, effects.getOrDefault("poison", 0.0));
        assertEquals(1.5, effects.getOrDefault("volatility", 0.0));
    }

    @Test
    void samplingIsDeterministic() {
        List<String> first = TagRegistry.sampleTags(42L, 7, 1, PeriodicLaw.DEFAULT);
        List<String> second = TagRegistry.sampleTags(42L, 7, 1, PeriodicLaw.DEFAULT);
        assertEquals(first, second);
        assertFalse(first.isEmpty());
    }

    private static final class TermRegistryLike {
        static boolean has(String id) {
            return com.agsl.elesora.thermo.TermRegistry.has(id);
        }
    }
}
