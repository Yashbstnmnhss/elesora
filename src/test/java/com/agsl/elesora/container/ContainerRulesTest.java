package com.agsl.elesora.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.ResourceLocation;

class ContainerRulesTest {
    static ContainerRules shipped() throws Exception {
        URL url = ContainerRulesTest.class.getResource("/data/elesora/binding/container");
        assertNotNull(url, "containers must ship with the mod");
        Path root = Paths.get(url.toURI());
        Map<ResourceLocation, ContainerSpec> containers = new HashMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(path -> path.toString().endsWith(".json"))
                    .forEach(path -> {
                try (InputStream stream = Files.newInputStream(path)) {
                    JsonObject json = JsonParser.parseReader(
                            new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                    ResourceLocation id = ResourceLocation.parse(json.get("id").getAsString());
                    ContainerSpec spec = ContainerSpec.CODEC.parse(JsonOps.INSTANCE, json)
                            .result().orElseThrow();
                    containers.put(id, spec);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        }
        return new ContainerRules(containers);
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
    void conditionalRuleMatchesPredicate() {
        ContainerRules rules = new ContainerRules(Map.of(), List.of(), List.of(
                new ContainerRules.ConditionalRule(new ContainerSpec("BARREL", 0.2),
                        id -> id.getPath().equals("barrel"))));
        assertTrue(rules.kindOf(ResourceLocation.parse("minecraft:barrel")).isPresent());
        assertFalse(rules.kindOf(ResourceLocation.parse("minecraft:furnace")).isPresent());
    }

    @Test
    void unknownKindIsRejectedByValidation() {
        ContainerRules rules = new ContainerRules(Map.of(
                ResourceLocation.parse("minecraft:furnace"), new ContainerSpec("NOT_A_KIND", 1.0)));
        assertFalse(rules.validate().isEmpty());
        assertFalse(rules.kindOf(ResourceLocation.parse("minecraft:furnace")).isPresent());
    }
}
