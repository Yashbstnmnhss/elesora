package com.agsl.elesora.presentation.lang;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageKeyParityTest {
    private static JsonObject language(String name) {
        try (InputStream stream = LanguageKeyParityTest.class.getResourceAsStream(
                "/assets/elesora/lang/" + name + ".json")) {
            assertTrue(stream != null, "missing language resource: " + name);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Unable to read language resource: " + name, error);
        }
    }

    private static Set<String> keys(JsonObject language) {
        Set<String> result = new TreeSet<>();
        language.entrySet().forEach(entry -> {
            assertFalse(entry.getValue().isJsonNull(), "null value for " + entry.getKey());
            assertTrue(entry.getValue().isJsonPrimitive(), "non-string value for " + entry.getKey());
            assertFalse(entry.getValue().getAsString().isBlank(), "blank value for " + entry.getKey());
            result.add(entry.getKey());
        });
        return result;
    }

    @Test
    void defaultAndChineseLanguagesCoverTheSameKeys() {
        JsonObject en = language("en_us");
        JsonObject zh = language("zh_cn");
        assertEquals(keys(en), keys(zh));
    }

    @Test
    void containerNamesArePresentInBothLanguages() {
        assertTrue(language("en_us").has("block.elesora.container"));
        assertTrue(language("en_us").has("item.elesora.container"));
        assertTrue(language("zh_cn").has("block.elesora.container"));
        assertTrue(language("zh_cn").has("item.elesora.container"));
        assertEquals("容器", language("zh_cn").get("block.elesora.container").getAsString());
        assertEquals("容器", language("zh_cn").get("item.elesora.container").getAsString());
    }
}
