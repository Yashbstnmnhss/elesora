package com.agsl.elesora.notation;

import com.agsl.elesora.notation.NotationHints.Expectation;
import com.agsl.elesora.notation.NotationHints.HintSession;
import com.agsl.elesora.notation.NotationHints.Suggestion;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotationHintTest {
    private static NotationRegistry registry() {
        return new NotationRegistry(
                List.of("hard", "toxic", "reactive"),
                Map.of("zulu", "v1=v3", "alpha", "v1-v3", "loop", "@loop"));
    }

    private static Suggestion suggest(String text, int cursor) {
        return NotationHints.suggest(text, cursor, registry());
    }

    private static List<String> candidates(String text) {
        return suggest(text, text.length()).candidates();
    }

    private static HintSession session(String text, int cursor) {
        return NotationHints.session(text, cursor, registry());
    }

    @Test
    void emptyPrefixOffersAtomStartsAndTerms() {
        Suggestion result = suggest("", 0);
        assertEquals(Expectation.TERM_START, result.expectation());
        assertEquals(List.of("v1", "v2", "v3", "v4", "?", "*", ">", "@"), result.candidates());
    }

    @Test
    void afterValenceOffersContinuations() {
        Suggestion result = suggest("v1", 2);
        assertEquals(Expectation.AFTER_ATOM, result.expectation());
        assertEquals(List.of("-", "=", "#", ":", ".", "->", "<->", "(", "@"), result.candidates());
        assertEquals(result.candidates(), candidates("v1 "));
        assertEquals(result.candidates(), candidates("v2P"));
        assertEquals(result.candidates(), candidates("v1-v2"));
    }

    @Test
    void afterBondOffersAtomStarts() {
        Suggestion result = suggest("v1=", 3);
        assertEquals(Expectation.AFTER_BOND, result.expectation());
        assertEquals(List.of("v1", "v2", "v3", "v4", "?", "*", "[tag]"), result.candidates());
    }

    @Test
    void afterConditionOpenOffersKeys() {
        Suggestion result = suggest("(", 1);
        assertEquals(Expectation.CONDITION_KEY, result.expectation());
        assertEquals(List.of("T", "cat", "hv", "e-", "g", "l", "s", "aq"), result.candidates());
        assertEquals(result.candidates(), candidates("v1 ("));
    }

    @Test
    void afterTemperatureColonOffersRange() {
        Suggestion result = suggest("(T:", 3);
        assertEquals(Expectation.CONDITION_VALUE, result.expectation());
        assertEquals(2001, result.candidates().size());
        assertEquals("0", result.candidates().get(0));
        assertEquals("2000", result.candidates().get(2000));

        Suggestion partial = suggest("(T:40", 5);
        assertFalse(partial.candidates().isEmpty());
        assertTrue(partial.candidates().stream().allMatch(value -> value.startsWith("40")));
        assertTrue(suggest("(T:2001", 7).candidates().isEmpty());
    }

    @Test
    void afterAtOffersSortedDefinedShortcuts() {
        Suggestion result = suggest("@", 1);
        assertEquals(Expectation.SHORTCUT, result.expectation());
        assertEquals(List.of("@alpha", "@loop", "@zulu"), result.candidates());

        Suggestion partial = suggest("@a", 2);
        assertEquals(List.of("@alpha"), partial.candidates());
    }

    @Test
    void prefixParsingIsSyntaxDerivedAndDeterministic() {
        assertEquals(Expectation.TERM_START, suggest("v1.", 3).expectation());
        assertEquals(Expectation.TERM_START, suggest("v1->", 4).expectation());
        assertEquals(Expectation.AFTER_BOND, suggest("v1=v3", 3).expectation());
        assertEquals(Expectation.AFTER_ATOM, suggest("R6{:}", 5).expectation());
        assertEquals(Expectation.AFTER_CONDITION, suggest("v1 (T:400)", 10).expectation());
        assertEquals(List.of("("), candidates("v1 (T:400)"));
        assertEquals(candidates("(T:4"), candidates("(T:4"));
        assertEquals(List.of("cat"), candidates("(c"));
        assertEquals(List.of("[hard]", "[reactive]", "[toxic]"), candidates("["));
    }

    @Test
    void invalidAndPartialPrefixesAreDeterministic() {
        for (String text : List.of("= v3", "v5", "v1 v3", "v1==", ")", "v1=(T:400)")) {
            Suggestion result = suggest(text, text.length());
            assertEquals(Expectation.INVALID, result.expectation(), text);
            assertTrue(result.candidates().isEmpty(), text);
        }
        assertTrue(suggest("v1@missing", 10).candidates().isEmpty());
        assertFalse(session("v1@missing", 10).open());
        Suggestion unmatchedKey = suggest("(X", 2);
        assertTrue(unmatchedKey.candidates().isEmpty());
        assertEquals(0, suggest("v1", -5).replaceStart());
        assertEquals(List.of("v1", "v2", "v3", "v4", "?", "*", ">", "@"), suggest("v1", 0).candidates());
    }

    @Test
    void tabCyclesCandidates() {
        HintSession hint = session("v1", 2);
        assertTrue(hint.open());
        assertEquals(0, hint.selected());
        assertEquals("-", hint.current());
        hint = hint.tab();
        assertEquals(1, hint.selected());
        assertEquals("=", hint.current());
        for (int i = 0; i < 7; i++) {
            hint = hint.tab();
        }
        assertEquals(8, hint.selected());
        assertEquals("@", hint.current());
        hint = hint.tab();
        assertEquals(0, hint.selected());
        assertEquals("-", hint.current());
    }

    @Test
    void enterAcceptsSelectedCandidateAndRecomputes() {
        HintSession hint = session("", 0).tab();
        assertEquals("v2", hint.current());
        hint = hint.accept();
        assertEquals("v2", hint.text());
        assertEquals(2, hint.cursor());
        assertEquals(Expectation.AFTER_ATOM, hint.expectation());
        assertEquals(0, hint.selected());

        HintSession bond = session("v1", 2).accept();
        assertEquals("v1-", bond.text());
        assertEquals(3, bond.cursor());
        assertEquals(Expectation.AFTER_BOND, bond.expectation());

        HintSession shortcut = session("@", 1).tab().accept();
        assertEquals("@loop", shortcut.text());
        assertEquals(5, shortcut.cursor());
        assertEquals(Expectation.AFTER_ATOM, shortcut.expectation());

        HintSession suffix = session("v1 ", 2).accept();
        assertEquals("v1- ", suffix.text());
        assertEquals(3, suffix.cursor());
    }

    @Test
    void escapeClosesAndBlocksFurtherTransitions() {
        HintSession hint = session("v1", 2).tab().close();
        assertFalse(hint.open());
        assertEquals(null, hint.current());
        HintSession afterTab = hint.tab();
        assertFalse(afterTab.open());
        assertEquals(1, afterTab.selected());
        HintSession afterAccept = hint.accept();
        assertFalse(afterAccept.open());
        assertEquals("v1", afterAccept.text());
        assertEquals(2, afterAccept.cursor());
        assertFalse(session("v1==", 4).open());
    }
}
