package com.agsl.elesora.presentation.text;

import com.agsl.elesora.presentation.lang.NameOverrides;
import com.agsl.elesora.presentation.lang.NamingRules;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class NameViewTest {
    private static final Path RULES = Path.of("src/main/resources/data/elesora/rules/naming.json");

    private static NamingRules rules() throws IOException {
        return NamingRules.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString(Files.readString(RULES, StandardCharsets.UTF_8)))
                .getOrThrow();
    }

    @Test
    void generatedNameIsCached() throws IOException {
        NameView view = new NameView(rules(), NameOverrides.EMPTY.withVersion(7L), 7L);
        AtomicInteger calls = new AtomicInteger();

        NameView.Projection first = view.resolve("element:0",
                () -> {
                    calls.incrementAndGet();
                    return "vor";
                },
                () -> "V");
        NameView.Projection second = view.resolve("element:0",
                () -> {
                    throw new AssertionError("cache miss recomputed the generated name");
                },
                () -> {
                    throw new AssertionError("cache miss recomputed the symbol");
                });

        assertEquals("vor", first.name());
        assertEquals("vor", second.name());
        assertEquals(NameView.Source.GENERATED, first.source());
        assertEquals(1, calls.get());
        assertEquals(1, view.cached());
    }

    @Test
    void overrideWinsAndInvalidatesTheCache() throws IOException {
        NamingRules rules = rules();
        NameOverrides original = NameOverrides.EMPTY.withVersion(7L);
        NameView view = new NameView(rules, original, 7L);
        view.resolve("motif:m1", () -> "old", () -> "V");

        NameOverrides changed = original.put("motif:m1", "chosen");
        view.update(rules, changed, 7L);
        NameView.Projection projection = view.resolve("motif:m1", () -> "old", () -> "V");

        assertEquals("chosen", projection.name());
        assertEquals(NameView.Source.OVERRIDE, projection.source());
        assertEquals("V", projection.symbol());
        view.update(rules, original, 7L);
        assertEquals("old", view.resolve("motif:m1", () -> "old", () -> "V").name());

        view.invalidate("motif:m1");
        assertEquals("fresh", view.resolve("motif:m1", () -> "fresh", () -> "V").name());
    }

    @Test
    void unknownNeverLeaksAConcreteSymbol() throws IOException {
        NamingRules rules = rules();
        NameView view = new NameView(rules, NameOverrides.EMPTY.withVersion(7L), 7L);

        NameView.Projection missing = view.resolve("element:missing", () -> null, () -> "Xx");
        assertEquals(rules.unknown(), missing.name());
        assertEquals(rules.unknownSymbol(), missing.symbol());
        assertEquals(NameView.Source.UNKNOWN, missing.source());
        assertNotEquals("Xx", missing.symbol());

        NamingRules stricter = new NamingRules(rules.unknown(), rules.unknownSymbol(),
                List.of("bad"), rules.labels());
        NameView filtered = new NameView(stricter, NameOverrides.EMPTY.withVersion(7L), 7L);
        assertEquals(stricter.unknown(), filtered.resolve("element:0", () -> "bad", () -> "Xx").name());
    }

    @Test
    void classAndMotifNamesAreViewsOverData() throws IOException {
        NamingRules rules = rules();
        NameView view = new NameView(rules, NameOverrides.EMPTY.withVersion(7L), 7L);

        assertEquals(rules.label("class:bond_pair"), view.className("bond_pair", () -> null).name());
        assertEquals(rules.label("motif:m1_bond_pair"), view.motifName("m1_bond_pair", () -> null).name());
        assertEquals(rules.unknown(), view.className("unknown_class", () -> null).name());
    }

    @Test
    void resolvingNamesDoesNotWriteBackToPrimitives() throws IOException {
        Map<String, String> generated = new TreeMap<>(Map.of("element:0", "vor"));
        NameOverrides overrides = NameOverrides.EMPTY.withVersion(9L);
        NameView view = new NameView(rules(), overrides, 9L);

        NameView.Projection projection = view.resolve("element:0",
                () -> generated.get("element:0"), () -> "V");

        assertEquals(Map.of("element:0", "vor"), generated);
        assertEquals(NameOverrides.EMPTY.withVersion(9L), overrides);
        assertEquals("vor", projection.name());
    }
}
