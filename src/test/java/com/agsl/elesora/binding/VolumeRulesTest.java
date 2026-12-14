package com.agsl.elesora.binding;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class VolumeRulesTest {
    @Test
    void javaDefaultMatchesTheDatapackFallback() throws Exception {
        try (InputStream stream = VolumeRulesTest.class.getResourceAsStream(
                "/data/elesora/binding/volume/default.json")) {
            double value = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().get("value").getAsDouble();
            assertEquals(VolumeRules.DEFAULT_FALLBACK, value, 1.0e-9);
        }
    }

    @Test
    void fallbackIsNotDuplicatedAsACoefficientFile() {
        assertNull(VolumeRulesTest.class.getResource("/data/elesora/binding/value/volume_fallback.json"));
    }
}
