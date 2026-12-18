package com.agsl.elesora.substance;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.CompoundLibrary;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.substance.element.WorldTableFactory;
import com.agsl.elesora.thermo.ThermoRules;
import com.agsl.elesora.thermo.ThermoRulesFixture;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class H1WbSeedReplayTest {
    private static final long[] REPLAY_SEEDS = {0L, 42L, 1234L, 9876L, 3854815890466530797L};
    private static final long[] VARIANT_SEEDS = {0L, 1L, 2L, 7L, 42L, 1234L};
    private static final Map<String, Double> BIAS = Map.of(
            "affinity", -0.4,
            "cohesion", 0.5,
            "energy", 1.25);
    private static final Path OUT = Path.of("build", "h1-wb-b14-seed");

    private static PeriodicLaw shippedLaw() throws IOException {
        try (InputStream stream = H1WbSeedReplayTest.class
                .getResourceAsStream("/data/elesora/rules/periodic_law.json")) {
            assertNotNull(stream, "periodic_law.json must ship with the mod");
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return PeriodicLaw.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        }
    }

    private static ElementTable worldTable(long seed, PeriodicLaw law,
                                           Map<String, Double> bias, ThermoRules rules) {
        CompoundLibrary.clear();
        ElementTable table = bias.isEmpty()
                ? WorldTableFactory.generateHealthy(seed, law, MarkovNames.DEFAULT, rules)
                : WorldTableFactory.generateHealthy(seed, bias, law, MarkovNames.DEFAULT, rules);
        CompoundLibrary.clear();
        return table;
    }

    private static ElementTable directTable(long seed, PeriodicLaw law) {
        CompoundLibrary.clear();
        ElementTable table = ElementTableGenerator.generate(seed, law, MarkovNames.DEFAULT);
        CompoundLibrary.clear();
        return table;
    }

    private static String orderedSummary(ElementTable table) {
        StringBuilder out = new StringBuilder();
        out.append("seed=").append(table.seed())
                .append(" size=").append(table.elements().size()).append('\n');
        for (Element element : table.elements()) {
            out.append(element.index()).append('|')
                    .append(element.period()).append('|')
                    .append(element.group()).append('|')
                    .append(element.symbol()).append('|')
                    .append(element.key()).append('|')
                    .append(element.valence()).append('|')
                    .append(element.affinity()).append('|')
                    .append(element.cohesion()).append('|')
                    .append(element.reactivity()).append('|')
                    .append(element.energy()).append('|')
                    .append(element.tags()).append('|')
                    .append(element.anomalous()).append('|')
                    .append(element.coreCount()).append('|')
                    .append(element.abundance()).append('|')
                    .append(element.stable()).append('\n');
        }
        return out.toString();
    }

    private static String encodedJson(ElementTable table) {
        return ElementTable.CODEC.encodeStart(JsonOps.INSTANCE, table)
                .result().orElseThrow().toString();
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void write(String name, String content) throws IOException {
        Files.createDirectories(OUT);
        Files.writeString(OUT.resolve(name), content, StandardCharsets.UTF_8);
    }

    private static void assertCodecRoundTrip(ElementTable table) {
        String json = encodedJson(table);
        ElementTable decoded = ElementTable.CODEC
                .parse(JsonOps.INSTANCE, GsonHelper.parse(json))
                .result().orElseThrow();
        assertEquals(table, decoded);
        assertEquals(json, encodedJson(decoded));

        CompoundTag tag = (CompoundTag) ElementTable.CODEC
                .encodeStart(NbtOps.INSTANCE, table).result().orElseThrow();
        ElementTable fromNbt = ElementTable.CODEC
                .parse(NbtOps.INSTANCE, tag).result().orElseThrow();
        assertEquals(table, fromNbt);
        assertEquals(orderedSummary(table), orderedSummary(fromNbt));
    }

    private static void assertActualConstraints(ElementTable table, long requestedSeed, ThermoRules rules,
                                                boolean unbiased) {
        assertNotNull(table);
        List<Element> elements = table.elements();
        assertTrue(elements.size() >= 32 && elements.size() <= 120,
                () -> "element count outside generator budget: " + elements.size());
        Set<String> symbols = new HashSet<>();
        Set<String> keys = new HashSet<>();
        Set<Integer> valences = new HashSet<>();
        Set<String> tags = new HashSet<>();
        for (int i = 0; i < elements.size(); i++) {
            Element element = elements.get(i);
            assertEquals(i, element.index(), () -> "element order must follow index, requestedSeed=" + requestedSeed);
            assertTrue(element.period() >= 1, () -> "period must be positive at index " + element.index());
            assertTrue(element.group() >= 1, () -> "group must be positive at index " + element.index());
            assertTrue(element.valence() >= 0 && element.valence() <= 4,
                    () -> "valence outside 0..4 at index " + element.index());
            assertNotNull(element.symbol());
            assertTrue(!element.symbol().isBlank(), () -> "blank symbol at index " + element.index());
            assertTrue(symbols.add(element.symbol()), () -> "duplicate symbol " + element.symbol());
            assertNotNull(element.key());
            assertTrue(!element.key().isBlank(), () -> "blank key at index " + element.index());
            assertTrue(keys.add(element.key()), () -> "duplicate key " + element.key());
            assertTrue(Double.isFinite(element.affinity()),
                    () -> "non-finite affinity at index " + element.index());
            assertTrue(Double.isFinite(element.cohesion()),
                    () -> "non-finite cohesion at index " + element.index());
            assertTrue(Double.isFinite(element.reactivity()),
                    () -> "non-finite reactivity at index " + element.index());
            assertTrue(Double.isFinite(element.energy()),
                    () -> "non-finite energy at index " + element.index());
            assertTrue(!element.tags().isEmpty(), () -> "element must carry tags at index " + element.index());
            assertEquals(element.tags().size(), new HashSet<>(element.tags()).size(),
                    () -> "duplicate tags at index " + element.index());
            tags.addAll(element.tags());
            if (unbiased) {
                assertTrue(element.coreCount() > 0,
                        () -> "core count must be positive at index " + element.index());
            } else {
                assertTrue(element.coreCount() >= 0,
                        () -> "core count must not be negative at index " + element.index());
                assertTrue(element.affinity() >= 0.0 && element.affinity() <= 10.0,
                        () -> "biased affinity outside clamp at index " + element.index());
                assertTrue(element.cohesion() >= 0.0 && element.cohesion() <= 10.0,
                        () -> "biased cohesion outside clamp at index " + element.index());
                assertTrue(element.reactivity() >= 0.0 && element.reactivity() <= 10.0,
                        () -> "biased reactivity outside clamp at index " + element.index());
                assertTrue(element.energy() >= 0.0 && element.energy() <= 10.0,
                        () -> "biased energy outside clamp at index " + element.index());
            }
            assertTrue(element.abundance() > 0.0 && element.abundance() <= 1.0,
                    () -> "abundance outside (0,1] at index " + element.index());
            assertTrue(element.stable(), () -> "main variant must be stable at index " + element.index());
            valences.add(element.valence());
        }
        assertTrue(valences.size() >= 3, () -> "healthy table needs >=3 valence classes: " + valences);
        assertTrue(tags.size() >= 3, () -> "healthy table needs >=3 tags: " + tags);
        if (unbiased) {
            assertTrue(WorldTableFactory.isHealthy(table, CompoundGenerator.sample(table, 200), rules),
                    () -> "WorldTableFactory output violates health checks for requestedSeed=" + requestedSeed
                            + " tableSeed=" + table.seed());
        }
        CompoundLibrary.clear();
    }

    @Test
    void sameSeedWorldTableReplaysCompleteOrderedResultAndVersion() throws IOException {
        PeriodicLaw law = shippedLaw();
        ThermoRules rules = ThermoRulesFixture.RULES;
        StringBuilder evidence = new StringBuilder();
        for (long seed : REPLAY_SEEDS) {
            ElementTable first = worldTable(seed, law, Map.of(), rules);
            ElementTable second = worldTable(seed, law, Map.of(), rules);
            assertEquals(first.seed(), second.seed(), () -> "returned table seed changed on replay: " + seed);
            assertEquals(first, second, () -> "complete ordered table changed on replay: " + seed);
            assertEquals(first.elements(), second.elements(), () -> "ordered elements changed on replay: " + seed);
            assertEquals(orderedSummary(first), orderedSummary(second));
            assertEquals(encodedJson(first), encodedJson(second));
            assertCodecRoundTrip(first);

            ElementTable biasedFirst = worldTable(seed, law, BIAS, rules);
            ElementTable biasedSecond = worldTable(seed, law, BIAS, rules);
            assertEquals(biasedFirst.seed(), biasedSecond.seed());
            assertEquals(biasedFirst, biasedSecond, () -> "biased table changed on replay: " + seed);
            assertEquals(orderedSummary(biasedFirst), orderedSummary(biasedSecond));
            assertEquals(encodedJson(biasedFirst), encodedJson(biasedSecond));
            assertCodecRoundTrip(biasedFirst);

            String summary = orderedSummary(first);
            evidence.append("seed=").append(seed)
                    .append(" tableSeed=").append(first.seed())
                    .append(" size=").append(first.elements().size())
                    .append(" digest=").append(sha256(summary)).append('\n');
            write("same-seed-" + seed + ".txt", summary);
        }
        write("same-seed-summary.txt", evidence.toString());
    }

    @Test
    void sameSeedShippedLawGeneratorReplayCoversAllFieldsAndSeedMetadata() throws IOException {
        PeriodicLaw law = shippedLaw();
        for (long seed : new long[]{1234L, 9876L}) {
            ElementTable first = directTable(seed, law);
            ElementTable second = directTable(seed, law);
            assertEquals(seed, first.seed());
            assertEquals(seed, second.seed());
            assertEquals(first, second, () -> "direct generator table changed on replay: " + seed);
            assertEquals(first.elements(), second.elements());
            assertEquals(orderedSummary(first), orderedSummary(second));
            assertEquals(encodedJson(first), encodedJson(second));
            assertCodecRoundTrip(first);
        }
    }

    @Test
    void differentSeedsOnlyEnforceActualConstraints() throws IOException {
        PeriodicLaw law = shippedLaw();
        ThermoRules rules = ThermoRulesFixture.RULES;
        StringBuilder evidence = new StringBuilder();
        for (long seed : VARIANT_SEEDS) {
            ElementTable table = worldTable(seed, law, Map.of(), rules);
            assertActualConstraints(table, seed, rules, true);
            String summary = orderedSummary(table);
            evidence.append("seed=").append(seed)
                    .append(" tableSeed=").append(table.seed())
                    .append(" size=").append(table.elements().size())
                    .append(" digest=").append(sha256(summary)).append('\n');
            write("different-seed-" + seed + ".txt", summary);

            ElementTable biased = worldTable(seed, law, BIAS, rules);
            assertActualConstraints(biased, seed, rules, false);
            write("different-seed-biased-" + seed + ".txt", orderedSummary(biased));
        }
        write("different-seed-summary.txt", evidence.toString());
    }
}
