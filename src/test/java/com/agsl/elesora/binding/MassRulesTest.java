package com.agsl.elesora.binding;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MassRulesTest {
    @Test
    void cookingRetentionConstantsAreGone() throws Exception {
        JsonObject json = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/elesora/rules/mass.json"))).getAsJsonObject();
        assertFalse(json.has("retention"));
        assertFalse(json.has("fallback_retention"));
        assertTrue(json.has("alpha"));
        assertTrue(json.has("kappa"));
    }

    @Test
    void ventAndEnthalpySplitTheDeficit() {
        MassRules rules = MassRules.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow();
        assertEquals(0.6, rules.alpha(), 1.0e-9);
        assertEquals(1.0, rules.kappa(), 1.0e-9);
        assertEquals(0.6, rules.ventOf(1.0), 1.0e-9);
        assertEquals(0.4, rules.enthalpyOf(1.0), 1.0e-9);
        assertEquals(0.0, rules.ventOf(-1.0), 1.0e-9);
    }
}
