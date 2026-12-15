package com.agsl.elesora.binding.form;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PropertyPredicateTest {
    @Test
    void evaluatesMaterialPropertiesAndCombinators() {
        var predicate = JsonParser.parseString("""
                { "condition": "elesora:all_of", "terms": [
                  { "condition": "elesora:material_property", "property": "cohesion", "min": 1.0 },
                  { "condition": "elesora:not", "term": {
                    "condition": "elesora:material_property", "property": "conductivity", "max": 0.25
                  } }
                ] }
                """);
        List<String> warnings = new ArrayList<>();
        assertTrue(PropertyPredicate.validate(predicate, warnings::add));
        assertTrue(PropertyPredicate.test(predicate,
                Map.of("cohesion", 1.5, "conductivity", 0.8)));
        assertFalse(PropertyPredicate.test(predicate,
                Map.of("cohesion", 0.5, "conductivity", 0.8)));
    }

    @Test
    void rejectsItemWhitelistConditions() {
        var predicate = JsonParser.parseString("""
                { "condition": "elesora:item_id", "id": "minecraft:glass" }
                """);
        List<String> warnings = new ArrayList<>();
        assertFalse(PropertyPredicate.validate(predicate, warnings::add));
        assertTrue(warnings.size() == 1);
    }
}
