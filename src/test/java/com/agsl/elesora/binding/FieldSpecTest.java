package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.ResourceLocation;

class FieldSpecTest {
    @AfterEach
    void reset() {
        FieldSpec.Holder.set(List.of());
    }

    @Test
    void shippedFieldsUseRoleOrTagOnly() throws Exception {
        FieldSpec nether = load("nether");
        assertTrue(nether.abundance().keySet().stream()
                .allMatch(key -> key.startsWith("role:") || key.startsWith("tag:")));
        assertEquals(ResourceLocation.parse("minecraft:the_nether"), nether.dimension());
        assertTrue(nether.bias().containsKey("energy"));
    }

    @Test
    void concreteElementKeysAreRejected() {
        var json = JsonParser.parseString("""
                { "id": "elesora:bad", "dimension": "minecraft:overworld",
                  "abundance": { "sulfur": 2.0 } }
                """);
        assertTrue(FieldSpec.decode(json).error().isPresent());
    }

    @Test
    void biasMergesPerDimension() throws Exception {
        FieldSpec.Holder.set(List.of(load("overworld"), load("nether"), load("end")));
        assertEquals(0.2, FieldSpec.Holder.biasFor(ResourceLocation.parse("minecraft:the_nether"))
                .get("energy"), 1.0e-9);
        assertTrue(FieldSpec.Holder.biasFor(ResourceLocation.parse("minecraft:overworld"))
                .containsKey("affinity"));
        assertTrue(FieldSpec.Holder.abundanceFor(ResourceLocation.parse("minecraft:the_end"))
                .containsKey("role:inert"));
    }

    private static FieldSpec load(String name) throws Exception {
        try (InputStream stream = FieldSpecTest.class
                .getResourceAsStream("/data/elesora/binding/field/" + name + ".json")) {
            assertTrue(stream != null, name + " field must ship");
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return FieldSpec.decode(json).result().orElseThrow();
        }
    }
}
