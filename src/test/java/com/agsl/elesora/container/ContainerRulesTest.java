package com.agsl.elesora.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

class ContainerRulesTest {
    static ContainerRules shipped() throws Exception {
        try (InputStream stream = ContainerRulesTest.class.getResourceAsStream(
                "/data/elesora/world/containers.json")) {
            assertNotNull(stream, "containers.json must ship with the mod");
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return ContainerRules.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        }
    }

    @Test
    void shippedContainersParse() throws Exception {
        ContainerRules rules = shipped();
        assertTrue(rules.containers().size() >= 10, "expected a usable container set");
        assertEquals(ContainerKind.FURNACE,
                rules.kindOf(ResourceLocation.parse("minecraft:furnace")).orElseThrow());
        assertEquals(ContainerKind.CAMPFIRE,
                rules.kindOf(ResourceLocation.parse("minecraft:soul_campfire")).orElseThrow());
        assertTrue(rules.validate().isEmpty(), "shipped containers must validate: " + rules.validate());
    }

    @Test
    void conductanceIsDataDriven() throws Exception {
        ContainerRules rules = shipped();
        double furnace = rules.conductanceOf(ResourceLocation.parse("minecraft:furnace"));
        double barrel = rules.conductanceOf(ResourceLocation.parse("minecraft:barrel"));
        assertTrue(furnace > barrel, "barrel must be better insulated than a furnace");
        assertTrue(barrel > 0.0);
    }

    @Test
    void unknownIdIsAbsent() throws Exception {
        ContainerRules rules = shipped();
        assertFalse(rules.kindOf(ResourceLocation.parse("minecraft:stone")).isPresent());
        assertFalse(rules.kindOf(ResourceLocation.parse("elesora:not_a_block")).isPresent());
        assertEquals(0.0, rules.conductanceOf(ResourceLocation.parse("minecraft:stone")), 0.0001);
    }

    @Test
    void unknownKindIsRejectedByValidation() {
        ContainerRules rules = new ContainerRules(java.util.Map.of(
                ResourceLocation.parse("minecraft:furnace"), new ContainerSpec("NOT_A_KIND", 1.0)));
        assertFalse(rules.validate().isEmpty());
        assertFalse(rules.kindOf(ResourceLocation.parse("minecraft:furnace")).isPresent());
    }
}
