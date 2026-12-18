package com.agsl.elesora.notation;

import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.notation.NotationParser.ParseResult;
import com.agsl.elesora.notation.Token.Kind;
import com.agsl.elesora.presentation.text.NotationText;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbNotationBoundaryTest {
    private static NotationRegistry registry() {
        return new NotationRegistry(
                List.of("hard", "toxic", "reactive", "inert", "volatile", "conductive"),
                Map.of("carbonyl", "v1=v3", "pair", "v1-v3", "loop", "@loop"));
    }

    private static ParseResult parsed(String text) {
        return parsed(text, registry());
    }

    private static ParseResult parsed(String text, NotationRegistry registry) {
        return NotationParser.parse(text, registry);
    }

    private static void assertRejected(String text, NotationError expected) {
        ParseResult result = parsed(text);
        assertFalse(result.ok(), String.valueOf(text) + " should be rejected");
        assertEquals(expected, result.error(), String.valueOf(text) + " error code");
        assertTrue(result.tokens().isEmpty(), String.valueOf(text) + " rejected token list");
    }

    private static void assertRoundTrip(String input, String canonical) {
        ParseResult first = parsed(input);
        assertTrue(first.ok(), input + " should parse, got " + first.error());
        assertEquals(canonical, NotationCanonical.of(first.tokens()), input + " canonical text");
        ParseResult second = parsed(canonical);
        assertTrue(second.ok(), canonical + " should reparse, got " + second.error());
        assertEquals(first.tokens(), second.tokens(), input + " token identity");
        assertEquals(canonical, NotationCanonical.of(second.tokens()));
        assertCompilationIdentity(first.tokens(), second.tokens(), input);
    }

    private static void assertSameIdentity(String variant, String reference, String canonical) {
        ParseResult variantResult = parsed(variant);
        assertTrue(variantResult.ok(), variant + " should parse, got " + variantResult.error());
        ParseResult referenceResult = parsed(reference);
        assertTrue(referenceResult.ok(), reference + " should parse, got " + referenceResult.error());
        assertEquals(referenceResult.tokens(), variantResult.tokens(), variant + " token identity");
        assertEquals(canonical, NotationCanonical.of(variantResult.tokens()));
        assertCompilationIdentity(referenceResult.tokens(), variantResult.tokens(), variant);
    }

    private static void assertCompilationIdentity(List<Token> first, List<Token> second, String label) {
        JsonObject firstJson = NotationCompiler.compile(first);
        JsonObject secondJson = NotationCompiler.compile(second);
        assertEquals(firstJson.toString(), secondJson.toString(), label + " compiled identity");
        NotationBinding.Compilation firstBinding = NotationBinding.compileOrError(first);
        NotationBinding.Compilation secondBinding = NotationBinding.compileOrError(second);
        assertEquals(firstBinding.ok(), secondBinding.ok(), label + " binding ok");
        assertEquals(firstBinding.error(), secondBinding.error(), label + " binding error");
        assertEquals(bindingSpecs(firstBinding), bindingSpecs(secondBinding), label + " binding specs");
    }

    private static List<String> bindingSpecs(NotationBinding.Compilation compilation) {
        return compilation.groups().stream().map(group -> group.spec().toString()).toList();
    }

    private static JsonObject compile(String text) {
        ParseResult result = parsed(text);
        assertTrue(result.ok(), text + " should parse, got " + result.error());
        return NotationCompiler.compile(result.tokens());
    }

    private static String repeatedTerms(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                text.append('.');
            }
            text.append("v1=v3");
        }
        return text.toString();
    }

    private static String nestedRings(int depth) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < depth; i++) {
            text.append("R6{");
        }
        text.append(':');
        for (int i = 0; i < depth; i++) {
            text.append('}');
        }
        return text.toString();
    }

    private static NotationRegistry chainRegistry(int depth) {
        Map<String, String> shortcuts = new LinkedHashMap<>();
        for (int i = 1; i <= depth; i++) {
            shortcuts.put("s" + i, i == depth ? "v1" : "@s" + (i + 1));
        }
        return new NotationRegistry(List.of(), shortcuts);
    }

    @Test
    void emptyAndBlankInputsAreRejectedAsEmpty() {
        for (String text : new String[]{null, "", " ", "\t\n\r  "}) {
            ParseResult result = parsed(text);
            assertFalse(result.ok(), String.valueOf(text) + " should be rejected");
            assertEquals(NotationError.E_EMPTY, result.error());
            assertTrue(result.tokens().isEmpty());
            assertEquals("", NotationCanonical.of(result.tokens()));
        }
        assertEquals("", NotationCanonical.of(List.of()));
    }

    @Test
    void tokenLimitIsExactAtSixtyFour() {
        String base = repeatedTerms(16);
        ParseResult sixtyThree = parsed(base);
        assertTrue(sixtyThree.ok(), "63 tokens should parse: " + sixtyThree.error());
        assertEquals(63, sixtyThree.tokens().size());
        String atLimit = base + " (cat)";
        ParseResult sixtyFour = parsed(atLimit);
        assertTrue(sixtyFour.ok(), "64 tokens should parse: " + sixtyFour.error());
        assertEquals(64, sixtyFour.tokens().size());
        assertRoundTrip(atLimit, atLimit);
        assertRejected(atLimit + " (T:400)", NotationError.E_TOO_MANY_TOKENS);
    }

    @Test
    void structuralSymbolsRoundTrip() {
        assertRoundTrip("v1-v2", "v1-v2");
        assertRoundTrip("v1=v2", "v1=v2");
        assertRoundTrip("v1#v2", "v1#v2");
        assertRoundTrip("v1:v2", "v1:v2");
        assertRoundTrip(">", ">");
        assertRoundTrip("v1-v3.>", "v1-v3.>");
        assertRoundTrip("v1=v3 -> v1-v3.> (T:400) (cat)", "v1=v3 -> v1-v3.> (T:400) (cat)");
        assertRoundTrip("v1=v3 <-> v1-v3.> (cat) (T:400)", "v1=v3 <-> v1-v3.> (T:400) (cat)");
        assertRoundTrip("R3{:}", "R3{:}");
        assertRoundTrip("R6{:}", "R6{:}");
        assertRoundTrip("R12{:}", "R12{:}");
        assertRoundTrip("R6{R6{:}}", "R6{R6{:}}");
        assertRoundTrip("~v1", "~v1");
        assertRoundTrip("~?", "~?");
        assertRoundTrip("?=?", "?=?");
        assertRoundTrip("[hard]=?", "[hard]=?");
        assertRoundTrip("v2P-v1.>", "v2P-v1.>");
        assertRoundTrip("@pair", "v1-v3");
    }

    @Test
    void structuralSymbolsCompileToDocumentedPredicates() {
        JsonArray tripleConditions = compile("v1#v2").getAsJsonArray("terms")
                .get(0).getAsJsonObject().getAsJsonArray("terms");
        assertEquals(3, tripleConditions.get(1).getAsJsonObject().get("order").getAsInt());
        JsonArray delocalizedConditions = compile("v1:v2").getAsJsonArray("terms")
                .get(0).getAsJsonObject().getAsJsonArray("terms");
        assertEquals(0, delocalizedConditions.get(1).getAsJsonObject().get("order").getAsInt());
        JsonObject attach = compile(">").getAsJsonArray("terms")
                .get(0).getAsJsonObject().getAsJsonArray("terms").get(0).getAsJsonObject();
        assertEquals("elesora:open_valence", attach.get("condition").getAsString());
        assertEquals(2, compile("v1=v3 <-> v1-v3").getAsJsonArray("terms").size());
    }

    @Test
    void ringSizeAndNestingBoundariesAreEnforced() {
        assertRoundTrip("R3", "R3");
        assertRoundTrip("R12", "R12");
        assertRejected("R2", NotationError.E_EXPECTED_ATOM);
        assertRejected("R13", NotationError.E_EXPECTED_ATOM);
        String depthFour = nestedRings(4);
        assertRoundTrip(depthFour, depthFour);
        assertRejected(nestedRings(5), NotationError.E_RING_TOO_DEEP);
        assertRejected("R6{", NotationError.E_UNCLOSED_RING);
        assertRejected("}", NotationError.E_UNCLOSED_RING);
    }

    @Test
    void syntaxVariantsShareIdentity() {
        assertSameIdentity("  v1 = v3  ", "v1=v3", "v1=v3");
        assertSameIdentity("v2[hard]P", "v2P[hard]", "v2P[hard]");
        assertSameIdentity("[hard]v2P", "v2P[hard]", "v2P[hard]");
        assertSameIdentity("[toxic][hard]v2P", "v2P[hard][toxic]", "v2P[hard][toxic]");
        assertSameIdentity("@carbonyl", "v1=v3", "v1=v3");
        assertSameIdentity("@pair", "v1-v3", "v1-v3");
        assertSameIdentity("v1=v3 (cat) (T:400)", "v1=v3 (T:400) (cat)", "v1=v3 (T:400) (cat)");
        assertSameIdentity("(T:0400)", "(T:400)", "(T:400)");
        assertSameIdentity("$1-v2 . $1=v3", "$1-v2.$1=v3", "$1-v2.$1=v3");
        assertSameIdentity("$1-?.$1=? (cat) (T:400)", "$1-?.$1=? (T:400) (cat)",
                "$1-?.$1=? (T:400) (cat)");
    }

    @Test
    void shortcutExpansionBoundariesAreEnforced() {
        assertRejected("@loop", NotationError.E_RECURSIVE_SHORTCUT);
        assertRejected("@missing", NotationError.E_UNKNOWN_SHORTCUT);
        assertRejected("@", NotationError.E_UNKNOWN_SHORTCUT);
        ParseResult depthEight = parsed("@s1", chainRegistry(8));
        assertTrue(depthEight.ok(), "@s1 at depth 8 should parse: " + depthEight.error());
        assertEquals(parsed("v1").tokens(), depthEight.tokens());
        ParseResult depthNine = parsed("@s1", chainRegistry(9));
        assertFalse(depthNine.ok());
        assertEquals(NotationError.E_TOO_MANY_TOKENS, depthNine.error());
        String wide = repeatedTerms(16);
        Map<String, String> shortcuts = new LinkedHashMap<>();
        shortcuts.put("wide", wide);
        NotationRegistry budget = new NotationRegistry(List.of(), shortcuts);
        ParseResult alone = parsed("@wide", budget);
        assertTrue(alone.ok(), "@wide should parse: " + alone.error());
        assertEquals(parsed(wide).tokens(), alone.tokens());
        ParseResult overflow = parsed("@wide.v1", budget);
        assertFalse(overflow.ok());
        assertEquals(NotationError.E_TOO_MANY_TOKENS, overflow.error());
    }

    @Test
    void variableBindingsRoundTripAndPreserveIdentity() {
        assertRoundTrip("$1-v2.$1=v3", "$1-v2.$1=v3");
        assertRoundTrip("$1-?.$1=? (T:400)", "$1-?.$1=? (T:400)");
        assertRoundTrip("$64", "$64");
        JsonObject compiled = compile("$64");
        assertEquals(1, compiled.getAsJsonArray("bindings").size());
        assertRejected("$0", NotationError.E_INVALID_VARIABLE);
        assertRejected("$65", NotationError.E_INVALID_VARIABLE);
        assertRejected("$", NotationError.E_INVALID_VARIABLE);
        assertRejected("$x", NotationError.E_INVALID_VARIABLE);
        assertRejected("$1$2", NotationError.E_DUPLICATE_VARIABLE);
        assertRejected("$1-$1", NotationError.E_INVALID_BINDING);
        assertRejected("$1-v2 -> $1=v3", NotationError.E_INVALID_BINDING);
        assertRejected("$1.R6{:}", NotationError.E_INVALID_BINDING);
    }

    @Test
    void unsupportedOrOutOfRangeTokensAreRejected() {
        assertRoundTrip("(T:0)", "(T:0)");
        assertRoundTrip("(T:2000)", "(T:2000)");
        assertRoundTrip("(cat)", "(cat)");
        assertRejected("(T:2001)", NotationError.E_CONDITION_RANGE);
        assertRejected("(T:-1)", NotationError.E_CONDITION_RANGE);
        assertRejected("(T)", NotationError.E_CONDITION_RANGE);
        assertRejected("()", NotationError.E_CONDITION_RANGE);
        assertRejected("(T: 400)", NotationError.E_CONDITION_RANGE);
        assertRejected("(T:400 )", NotationError.E_CONDITION_RANGE);
        assertRejected("(T:999999999999)", NotationError.E_CONDITION_RANGE);
        assertRejected("v0", NotationError.E_EXPECTED_ATOM);
        assertRejected("v5", NotationError.E_EXPECTED_ATOM);
        assertRejected("v", NotationError.E_EXPECTED_ATOM);
        assertRejected("R999999999999", NotationError.E_EXPECTED_ATOM);
        assertRejected("$999999999999", NotationError.E_INVALID_VARIABLE);
        assertRejected("-v1", NotationError.E_EXPECTED_ATOM);
        assertRejected("v1-", NotationError.E_EXPECTED_ATOM);
        assertRejected("v1==v2", NotationError.E_EXPECTED_ATOM);
        assertRejected("-> v1", NotationError.E_ARROW_SIDE_EMPTY);
        assertRejected("v1 -> ", NotationError.E_ARROW_SIDE_EMPTY);
        assertRejected("v1 -> -> v3", NotationError.E_ARROW_SIDE_EMPTY);
        assertRejected("[missing]", NotationError.E_UNKNOWN_TAG);
        assertRejected("[Hard]", NotationError.E_EXPECTED_ATOM);
        assertRejected("[hard", NotationError.E_EXPECTED_ATOM);
        assertRejected("~~v1", NotationError.E_EXPECTED_ATOM);
        assertRejected("v1~", NotationError.E_EXPECTED_ATOM);
    }

    @Test
    void displayTextIsDerivedViewNotIdentity() {
        ParseResult result = parsed("v1=v3 -> v1-v3.> (T:400) (cat)");
        assertTrue(result.ok(), "sample should parse: " + result.error());
        List<Token> tokens = List.copyOf(result.tokens());
        String canonical = NotationCanonical.of(tokens);
        String compiled = NotationCompiler.compile(tokens).toString();
        Map<String, String> firstPalette = Map.of(
                "notation.atom", "#112233",
                "notation.bond", "#445566",
                "notation.ring", "#778899",
                "notation.condition", "#AABBCC",
                "notation.arrow", "#DDEEFF",
                "notation.dim", "#808080");
        Map<String, String> secondPalette = Map.of(
                "notation.atom", "#332211",
                "notation.bond", "#665544",
                "notation.ring", "#998877",
                "notation.condition", "#CCBBAA",
                "notation.arrow", "#FFEEDD",
                "notation.dim", "#404040");
        try {
            ColorRules.set(firstPalette);
            int firstAtom = NotationText.color(Kind.VALENCE);
            int firstBond = NotationText.color(Kind.BOND);
            StringBuilder display = new StringBuilder();
            for (Token token : tokens) {
                display.append(NotationCanonical.spanText(token));
            }
            String shown = display.toString().strip();
            assertEquals(canonical, shown);
            assertEquals(tokens, result.tokens());
            assertEquals(canonical, NotationCanonical.of(tokens));
            assertEquals(compiled, NotationCompiler.compile(tokens).toString());
            ColorRules.set(secondPalette);
            int secondAtom = NotationText.color(Kind.VALENCE);
            int secondBond = NotationText.color(Kind.BOND);
            assertNotEquals(firstAtom, secondAtom);
            assertNotEquals(firstBond, secondBond);
            assertEquals(tokens, result.tokens());
            assertEquals(canonical, NotationCanonical.of(tokens));
            assertEquals(compiled, NotationCompiler.compile(tokens).toString());
            ParseResult reparsed = parsed(shown);
            assertTrue(reparsed.ok(), "canonical display text should reparse: " + reparsed.error());
            assertEquals(tokens, reparsed.tokens());
            assertEquals(compiled, NotationCompiler.compile(reparsed.tokens()).toString());
            assertEquals(canonical, NotationCanonical.of(reparsed.tokens()));
        } finally {
            ColorRules.set(Map.of());
        }
    }
}
