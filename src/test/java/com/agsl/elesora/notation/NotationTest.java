package com.agsl.elesora.notation;

import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.notation.NotationParser.ParseResult;
import com.agsl.elesora.notation.Token.Kind;
import com.agsl.elesora.presentation.text.NotationText;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class NotationTest {
    private static NotationRegistry registry() {
        return new NotationRegistry(
                List.of("hard", "toxic", "reactive", "inert", "volatile", "conductive"),
                Map.of("carbonyl", "v1=v3", "pair", "v1-v3", "loop", "@loop"));
    }

    private static ParseResult parsed(String text) {
        return NotationParser.parse(text, registry());
    }

    private static void assertRoundTrip(String input, String canonical) {
        ParseResult result = parsed(input);
        assertTrue(result.ok(), input + " should parse, got " + result.error());
        assertEquals(canonical, NotationCanonical.of(result.tokens()));
        ParseResult again = parsed(canonical);
        assertTrue(again.ok(), canonical + " should reparse");
        assertEquals(result.tokens(), again.tokens());
    }

    @Test
    void validExamplesRoundTrip() {
        assertRoundTrip("v1=v3", "v1=v3");
        assertRoundTrip("v2P-v1.>", "v2P-v1.>");
        assertRoundTrip("R6{:}", "R6{:}");
        assertRoundTrip("[hard]=?", "[hard]=?");
        assertRoundTrip("@carbonyl", "v1=v3");
        assertRoundTrip("v1=v3 -> v1-v3.> (T:400) (cat)", "v1=v3 -> v1-v3.> (T:400) (cat)");
    }

    @Test
    void atomClassesAndConditionsAreCanonicalized() {
        assertRoundTrip("v2[hard]P", "v2P[hard]");
        assertRoundTrip("v1=v3 (cat) (T:400)", "v1=v3 (T:400) (cat)");
    }

    @Test
    void invalidExamplesRejectedWithCodes() {
        assertReject("", NotationError.E_EMPTY);
        assertReject("v1=", NotationError.E_EXPECTED_ATOM);
        assertReject("= v3", NotationError.E_EXPECTED_ATOM);
        assertReject("v1 v3", NotationError.E_EXPECTED_DOT);
        assertReject("R6{", NotationError.E_UNCLOSED_RING);
        assertReject("v1=v3 ->", NotationError.E_ARROW_SIDE_EMPTY);
        assertReject("@loop", NotationError.E_RECURSIVE_SHORTCUT);
        assertReject("@missing", NotationError.E_UNKNOWN_SHORTCUT);
        assertReject("[unknown]", NotationError.E_UNKNOWN_TAG);
        assertReject("(T:2001)", NotationError.E_CONDITION_RANGE);
        assertReject("v5", NotationError.E_EXPECTED_ATOM);
        assertReject("R2", NotationError.E_EXPECTED_ATOM);
        assertReject("~", NotationError.E_EXPECTED_ATOM);
    }

    private static void assertReject(String input, NotationError expected) {
        ParseResult result = parsed(input);
        assertFalse(result.ok(), input + " should be rejected");
        assertEquals(expected, result.error(), input + " error code");
    }

    @Test
    void compiledPredicatesReuseDocumentedVocabulary() {
        JsonArray bondTerms = compile("v1=v3").getAsJsonArray("terms");
        assertEquals(1, bondTerms.size());
        JsonArray conditions = bondTerms.get(0).getAsJsonObject().getAsJsonArray("terms");
        assertEquals(3, conditions.size());
        assertEquals("elesora:valence", conditions.get(0).getAsJsonObject().get("condition").getAsString());
        assertEquals(1, conditions.get(0).getAsJsonObject().get("equals").getAsInt());
        assertEquals("elesora:bond_order", conditions.get(1).getAsJsonObject().get("condition").getAsString());
        assertEquals(2, conditions.get(1).getAsJsonObject().get("order").getAsInt());
        assertEquals(3, conditions.get(2).getAsJsonObject().get("equals").getAsInt());

        JsonArray tagTerms = compile("[hard]=?").getAsJsonArray("terms");
        JsonArray tagConditions = tagTerms.get(0).getAsJsonObject().getAsJsonArray("terms");
        assertEquals("elesora:has_tag", tagConditions.get(0).getAsJsonObject().get("condition").getAsString());
        assertEquals("hard", tagConditions.get(0).getAsJsonObject().get("tag").getAsString());
        assertEquals("minecraft:all_of", tagConditions.get(2).getAsJsonObject().get("condition").getAsString());

        JsonArray ringConditions = compile("R6{:}").getAsJsonArray("terms")
                .get(0).getAsJsonObject().getAsJsonArray("terms");
        assertEquals("elesora:ring_size", ringConditions.get(0).getAsJsonObject().get("condition").getAsString());
        assertEquals(6, ringConditions.get(0).getAsJsonObject().get("size").getAsInt());
        assertEquals(0, ringConditions.get(1).getAsJsonObject().get("order").getAsInt());

        JsonObject attach = compile(">").getAsJsonArray("terms").get(0).getAsJsonObject()
                .getAsJsonArray("terms").get(0).getAsJsonObject();
        assertEquals("elesora:open_valence", attach.get("condition").getAsString());

        JsonObject environment = null;
        for (JsonElement term : compile("v1=v3 -> v1-v3.> (T:400) (cat)")
                .getAsJsonArray("terms")) {
            JsonObject predicate = term.getAsJsonObject().getAsJsonArray("terms")
                    .get(0).getAsJsonObject();
            if (predicate.has("key") && "T".equals(predicate.get("key").getAsString())) {
                environment = predicate;
            }
        }
        assertNotNull(environment);
        assertEquals("elesora:environment", environment.get("condition").getAsString());
        assertEquals("T", environment.get("key").getAsString());
        assertEquals(400, environment.get("min").getAsInt());
    }

    private static JsonObject compile(String text) {
        return NotationCompiler.compile(parsed(text).tokens());
    }

    @Test
    void compilationAndCanonicalTextAreDeterministic() {
        String text = "v1=v3 -> v1-v3.> (T:400) (cat)";
        for (int i = 0; i < 4; i++) {
            ParseResult result = parsed(text);
            assertEquals("v1=v3 -> v1-v3.> (T:400) (cat)", NotationCanonical.of(result.tokens()));
            assertEquals(compile(text).toString(), NotationCompiler.compile(result.tokens()).toString());
        }
    }

    @Test
    void spanTextsJoinToCanonicalText() {
        String text = "v1=v3 -> v1-v3.> (T:400) (cat)";
        List<Token> tokens = parsed(text).tokens();
        StringBuilder joined = new StringBuilder();
        for (Token token : tokens) {
            joined.append(NotationCanonical.spanText(token));
        }
        assertEquals(NotationCanonical.of(tokens), joined.toString().strip());
        assertEquals("double bond", NotationText.hoverText(Token.bond("=")));
        assertEquals("6-membered ring", NotationText.hoverText(Token.ring(6)));
        assertEquals("T >= 400", NotationText.hoverText(Token.condition("T", 400)));
    }

    @Test
    void paletteKeysComeFromDatapackOnly() throws IOException {
        Path palette = Path.of("src/main/resources/data/elesora/rules/palette.json");
        JsonObject json = JsonParser.parseString(Files.readString(palette, StandardCharsets.UTF_8))
                .getAsJsonObject();
        for (String key : List.of("notation.atom", "notation.bond", "notation.ring",
                "notation.condition", "notation.arrow", "notation.dim")) {
            assertTrue(json.has(key) && json.get(key).isJsonPrimitive(), key + " must be in rules/palette.json");
        }
        Map<String, String> raw = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if (entry.getKey().startsWith("notation.")) {
                raw.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
        try {
            ColorRules.set(raw);
            int atom = NotationText.color(Kind.VALENCE);
            assertEquals(Integer.parseInt(raw.get("notation.atom").substring(1), 16), atom);
        } finally {
            ColorRules.set(Map.of());
        }
    }

    @Test
    void serverTextAssemblyHasNoHardcodedColorsOrClientImports() throws IOException {
        String textSource = Files.readString(
                Path.of("src/main/java/com/agsl/elesora/presentation/text/NotationText.java"),
                StandardCharsets.UTF_8);
        assertFalse(textSource.matches("(?s).*#[0-9a-fA-F]{6}.*"),
                "notation colors must come from the palette datapack");

        List<Path> sources = new java.util.ArrayList<>();
        sources.add(Path.of("src/main/java/com/agsl/elesora/presentation/text/NotationText.java"));
        sources.add(Path.of("src/main/java/com/agsl/elesora/presentation/text/NotationBoard.java"));
        try (Stream<Path> walk = Files.walk(Path.of("src/main/java/com/agsl/elesora/notation"))) {
            walk.filter(path -> path.toString().endsWith(".java")).forEach(sources::add);
        }
        for (Path source : sources) {
            String content = Files.readString(source, StandardCharsets.UTF_8);
            assertFalse(content.contains("net.minecraft.client"),
                    source + " must not import client code");
            assertFalse(content.contains("com.agsl.elesora.presentation.client"),
                    source + " must not import the client package");
        }
    }
}
