package com.agsl.elesora.notation;

import com.agsl.elesora.binding.MotifSpec;
import com.agsl.elesora.notation.NotationParser.ParseResult;
import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.compound.motif.MatchKind;
import com.agsl.elesora.substance.compound.motif.MatchResult;
import com.agsl.elesora.substance.compound.motif.MotifMatcher;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotationV2Test {
    private static NotationRegistry registry() {
        return new NotationRegistry(List.of("hard", "toxic"), Map.of("carbonyl", "v1=v3"));
    }

    private static ParseResult parsed(String text) {
        return NotationParser.parse(text, registry());
    }

    private static MoleculeGraph graph(int size, Bond... bonds) {
        List<Atom> atoms = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            atoms.add(new Atom(i, 0, 0.0F, 0.0F, 0.0F));
        }
        return new MoleculeGraph(atoms, List.of(bonds));
    }

    private static void assertRoundTrip(String input, String canonical) {
        ParseResult result = parsed(input);
        assertTrue(result.ok(), input + " should parse, got " + result.error());
        assertEquals(canonical, NotationCanonical.of(result.tokens()));
        ParseResult again = parsed(canonical);
        assertTrue(again.ok(), canonical + " should reparse");
        assertEquals(result.tokens(), again.tokens());
    }

    private static void assertReject(String input, NotationError expected) {
        ParseResult result = parsed(input);
        assertFalse(result.ok(), input + " should be rejected");
        assertEquals(expected, result.error(), input + " error code");
    }

    private static JsonObject compile(String text) {
        return NotationCompiler.compile(parsed(text).tokens());
    }

    @Test
    void v2IsCanonicalAndRoundTrips() {
        assertRoundTrip("$1-v2.$1=v3", "$1-v2.$1=v3");
        assertRoundTrip("$1-v2 . $1=v3", "$1-v2.$1=v3");
        assertRoundTrip("v2$1-v3.$1=v4", "v2$1-v3.$1=v4");
        assertRoundTrip("$1-?.$1=? (T:400)", "$1-?.$1=? (T:400)");
        assertRoundTrip("$1-v2.$2-v3.$1-v4", "$1-v2.$2-v3.$1-v4");
    }

    @Test
    void v1RemainsIndependentAndUnbound() {
        for (String text : List.of("v1=v3", "v2P-v1.>", "R6{:}", "[hard]=?",
                "v1=v3 -> v1-v3.> (T:400) (cat)")) {
            ParseResult result = parsed(text);
            assertTrue(result.ok(), text);
            NotationBinding.Compilation compilation = NotationBinding.compileOrError(result.tokens());
            assertTrue(compilation.ok(), text + " should not need binding");
            assertTrue(compilation.groups().isEmpty(), text + " must stay unbound");
            assertFalse(compile(text).has("bindings"), text + " must not emit bindings");
        }
        NotationBinding.Compilation independent = NotationBinding.compileOrError(
                parsed("?-? . ?=?").tokens());
        assertTrue(independent.ok());
        assertTrue(independent.groups().isEmpty());
    }

    @Test
    void v2KeepsPredicateStyleTerms() {
        JsonObject compiled = compile("$1-v2.$1=v3");
        JsonArray terms = compiled.getAsJsonArray("terms");
        assertEquals(2, terms.size());
        List<String> conditions = new ArrayList<>();
        for (JsonElement term : terms) {
            for (JsonElement condition : term.getAsJsonObject().getAsJsonArray("terms")) {
                conditions.add(condition.getAsJsonObject().get("condition").getAsString());
            }
        }
        assertTrue(conditions.contains("elesora:valence"));
        assertTrue(conditions.contains("elesora:bond_order"));
        JsonArray bindings = compiled.getAsJsonArray("bindings");
        assertEquals(1, bindings.size());
        assertEquals(1, compile("$1-?.$1=? (T:400)").getAsJsonArray("bindings").size());
    }

    @Test
    void crossTermMatchRequiresSharedAtom() {
        List<Token> tokens = parsed("$1-?.$1=?").tokens();
        MoleculeGraph joined = graph(3, new Bond(0, 1, 1.0), new Bond(0, 2, 2.0));
        assertEquals(MatchKind.MATCH, NotationBinding.evaluate(joined, tokens));
        List<MatchResult> results = NotationBinding.match(joined, tokens);
        assertEquals(1, results.size());
        assertArrayEquals(new int[]{0, 1, 2}, results.get(0).patternToHost());
        assertTrue(results.get(0).unmatchedAtoms().isEmpty());

        MoleculeGraph split = graph(4, new Bond(0, 1, 1.0), new Bond(2, 3, 2.0));
        assertEquals(MatchKind.NO_MATCH, NotationBinding.evaluate(split, tokens));
        assertEquals(MatchKind.NO_MATCH, NotationBinding.match(split, tokens).get(0).kind());
    }

    @Test
    void crossTermNoMatchOnWrongOrders() {
        List<Token> tokens = parsed("$1-?.$1=?").tokens();
        MoleculeGraph bothSingle = graph(3, new Bond(0, 1, 1.0), new Bond(0, 2, 1.0));
        MatchResult result = NotationBinding.match(bothSingle, tokens).get(0);
        assertEquals(MatchKind.NO_MATCH, result.kind());
        assertArrayEquals(new int[]{-1, -1, -1}, result.patternToHost());
        assertEquals(List.of(0, 1, 2), result.unmatchedAtoms());
    }

    @Test
    void bindingUsesStableIdsAcrossTerms() {
        List<NotationBinding.Group> groups = NotationBinding.compile(parsed("$1-v2.$2-v3.$1-v4").tokens());
        assertEquals(2, groups.size());
        JsonObject first = groups.get(0).spec();
        assertEquals("notation:0", first.get("id").getAsString());
        assertEquals("composite", first.get("kind").getAsString());
        JsonArray firstAtoms = first.getAsJsonArray("atoms");
        assertEquals(3, firstAtoms.size());
        assertEquals(List.of(0, 1, 2), CollectionsOf.ids(firstAtoms));
        JsonArray firstBonds = first.getAsJsonArray("bonds");
        assertEquals(2, firstBonds.size());

        JsonObject second = groups.get(1).spec();
        assertEquals("notation:1", second.get("id").getAsString());
        assertEquals(List.of(0, 1), CollectionsOf.ids(second.getAsJsonArray("atoms")));
    }

    @Test
    void compiledBindingIsMotifSpecCompatibleAndDeterministic() {
        String text = "$1-?.$1=?";
        JsonObject first = compile(text);
        JsonObject second = compile(text);
        assertEquals(first.toString(), second.toString());

        JsonElement spec = first.getAsJsonArray("bindings").get(0);
        MotifSpec motifSpec = MotifSpec.decode(spec).result().orElseThrow();
        MoleculeGraph host = graph(3, new Bond(0, 1, 1.0), new Bond(0, 2, 2.0));
        List<Token> tokens = parsed(text).tokens();
        assertEquals(MotifMatcher.match(host, motifSpec.toMotif()),
                MotifMatcher.match(host, NotationBinding.compile(tokens).get(0).motif()));
    }

    @Test
    void invalidV2SyntaxIsRejected() {
        assertReject("$", NotationError.E_INVALID_VARIABLE);
        assertReject("$x", NotationError.E_INVALID_VARIABLE);
        assertReject("$0", NotationError.E_INVALID_VARIABLE);
        assertReject("$65", NotationError.E_INVALID_VARIABLE);
        assertReject("$1$2", NotationError.E_DUPLICATE_VARIABLE);
        assertReject("$1-$1", NotationError.E_INVALID_BINDING);
        assertReject("$1-v2 -> $1=v3", NotationError.E_INVALID_BINDING);
        assertReject("$1.R6{:}", NotationError.E_INVALID_BINDING);
        assertReject("$1-$2.$2-$1", NotationError.E_INVALID_BINDING);
    }

    @Test
    void malformedBindingTokensAreRejectedByCompiler() {
        List<Token> malformed = List.of(Token.variable(0), Token.bond("-"), Token.unknown());
        assertThrows(IllegalArgumentException.class, () -> NotationBinding.compile(malformed));
    }

    private static final class CollectionsOf {
        static List<Integer> ids(JsonArray atoms) {
            List<Integer> ids = new ArrayList<>();
            for (JsonElement atom : atoms) {
                ids.add(atom.getAsJsonObject().get("id").getAsInt());
            }
            return ids;
        }
    }
}
