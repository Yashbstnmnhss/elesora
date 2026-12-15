package com.agsl.elesora.binding.form;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormRulesTest {
    private static final Set<String> ITEM_FORMS = Set.of(
            "raw", "nugget", "dust", "gem", "ingot", "plate", "rod", "brick", "shard");
    private static final Set<String> BLOCK_FORMS = Set.of(
            "block", "slab", "stairs", "wall", "pillar", "pane", "bars",
            "fence", "fence_gate", "door", "trapdoor", "cluster", "carpet");

    @Test
    void datapackRulesDeclareTheAlignedVocabulary() throws Exception {
        JsonElement json = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/elesora/rules/forms.json"), StandardCharsets.UTF_8));
        List<String> warnings = new ArrayList<>();
        FormRules rules = FormRules.load(json, warnings::add);
        assertTrue(warnings.isEmpty(), () -> "forms warnings: " + warnings);
        assertEquals(ITEM_FORMS.size() + BLOCK_FORMS.size(), rules.size());

        Set<String> itemIds = rules.rules().stream()
                .filter(rule -> rule.placement() == FormRules.Placement.ITEM)
                .map(rule -> rule.id().getPath())
                .collect(Collectors.toSet());
        Set<String> blockIds = rules.rules().stream()
                .filter(rule -> rule.placement() == FormRules.Placement.BLOCK)
                .map(rule -> rule.id().getPath())
                .collect(Collectors.toSet());
        assertEquals(ITEM_FORMS, itemIds);
        assertEquals(BLOCK_FORMS, blockIds);
        assertTrue(rules.rules().stream().allMatch(rule -> rule.id().getNamespace().equals("elesora")));
        for (JsonElement entry : json.getAsJsonObject().getAsJsonArray("forms")) {
            JsonObject object = entry.getAsJsonObject();
            assertFalse(object.has("volume"));
            assertFalse(object.has("mass"));
        }
    }

    @Test
    void loaderWarnsAndSkipsInvalidEntries() {
        JsonElement json = JsonParser.parseString("""
                {
                  "forms": [
                    { "id": "elesora:ingot", "placement": "item",
                      "when": { "condition": "elesora:item_id", "id": "minecraft:iron_ingot" } },
                    { "id": "elesora:ingot", "placement": "item",
                      "when": { "condition": "elesora:item_id", "id": "minecraft:gold_ingot" } },
                    { "id": "elesora:broken", "placement": "weird",
                      "when": { "condition": "elesora:item_id", "id": "minecraft:copper_ingot" } },
                    { "id": "elesora:empty", "placement": "item" }
                  ]
                }
                """);
        List<String> warnings = new ArrayList<>();
        FormRules rules = FormRules.load(json, warnings::add);
        assertEquals(1, rules.size());
        assertEquals(ResourceLocation.parse("elesora:ingot"), rules.rules().getFirst().id());
        assertEquals(3, warnings.size(), () -> "warnings: " + warnings);
    }

    @Test
    void requiresPredicateIsDecodedAndValidated() {
        JsonElement json = JsonParser.parseString("""
                {
                  "forms": [
                    { "id": "elesora:pane", "placement": "block",
                      "requires": { "condition": "elesora:material_property",
                                    "property": "conductivity", "max": 0.25 },
                      "when": { "condition": "elesora:item_id", "id": "minecraft:glass" } },
                    { "id": "elesora:bad", "placement": "item",
                      "requires": { "condition": "elesora:item_id", "id": "minecraft:iron_ingot" },
                      "when": { "condition": "elesora:item_id", "id": "minecraft:iron_ingot" } }
                  ]
                }
                """);
        List<String> warnings = new ArrayList<>();
        FormRules rules = FormRules.load(json, warnings::add);
        assertEquals(1, rules.size());
        assertNotNull(rules.byId(ResourceLocation.parse("elesora:pane")).requires());
        assertEquals(1, warnings.size(), () -> "warnings: " + warnings);
    }

    @Test
    void emptyRulesReturnUnknownMatch() {
        List<String> warnings = new ArrayList<>();
        FormRules rules = FormRules.load(new JsonObject(), warnings::add);
        assertEquals(FormRules.EMPTY.size(), rules.size());
        assertEquals(1, warnings.size());
        assertNull(rules.match(ResourceLocation.parse("minecraft:iron_ingot")));
        assertNotNull(FormProjection.of(ResourceLocation.parse("minecraft:iron_ingot")));
    }
}
