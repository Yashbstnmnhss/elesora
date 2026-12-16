package com.agsl.elesora.binding.growth;

import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlantDataShapeTest {
    private static final Path ROOT = Path.of("src/main/resources/data/elesora/binding");

    @Test
    void plantConversionsDecodeWithGrowthFields() throws IOException {
        ConversionSpec wheat = decode("conversion/growth_wheat.json");
        ConversionSpec oak = decode("conversion/growth_oak.json");
        ConversionSpec boneMeal = decode("conversion/growth_bone_meal.json");
        ConversionSpec compost = decode("conversion/decompose_bone_meal.json");

        assertEquals("growth", wheat.kind());
        assertTrue(wheat.growth().present());
        assertEquals(1, wheat.growth().soil().size());
        assertEquals(3, wheat.growth().medium().size());
        assertEquals(1, wheat.growth().byproduct().size());
        assertNotNull(wheat.growth().yield());

        assertEquals("growth", oak.kind());
        assertEquals(2, oak.growth().byproduct().size());

        assertTrue(boneMeal.growth().catalyst());
        assertTrue(boneMeal.growth().consumed());
        assertNull(boneMeal.growth().yield());

        assertEquals("decompose", compost.kind());
        assertEquals(7, compost.growth().layers());
        assertEquals(1, compost.growth().medium().size());
        assertTrue(compost.from().getFirst().tag());
        assertNotNull(compost.growth().yield());
    }

    @Test
    void growthAndCompostProbabilitiesAreValueProviders() {
        assertTrue(Files.isRegularFile(ROOT.resolve("value/growth_yield_wheat.json")));
        assertTrue(Files.isRegularFile(ROOT.resolve("value/growth_yield_tree.json")));
        assertTrue(Files.isRegularFile(ROOT.resolve("value/compost_layer_chance.json")));
    }

    private static ConversionSpec decode(String relative) throws IOException {
        String text = Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        return ConversionSpec.decode(JsonParser.parseString(text)).result().orElseThrow();
    }
}
