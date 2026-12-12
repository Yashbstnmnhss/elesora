package com.agsl.elesora.substance.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.nbt.NbtOps;

import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.thermo.ThermoRules;

import net.minecraft.util.GsonHelper;

class ElementTableGeneratorTest {
    @Test
    void sameSeedProducesSameTable() {
        long seed = 123456789L;
        ElementTable first = ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        ElementTable second = ElementTableGenerator.generate(seed, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        assertEquals(first.elements(), second.elements());
    }

    @Test
    void differentSeedsProduceDifferentTables() {
        ElementTable first = ElementTableGenerator.generate(1L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        ElementTable second = ElementTableGenerator.generate(2L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        assertFalse(first.elements().equals(second.elements()));
    }

    @Test
    void valenceFollowsMountainSequence() {
        ElementTable table = ElementTableGenerator.generate(42L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        List<Element> row = table.period(3);
        assertFalse(row.isEmpty());
        int checked = 0;
        int exact = 0;
        for (Element element : row) {
            if (!element.anomalous()) {
                int expected = PeriodicLaw.DEFAULT.valenceSequence().get((element.group() - 1) % 8);
                assertTrue(Math.abs(element.valence() - expected) <= 1);
                if (element.valence() == expected) {
                    exact++;
                }
                checked++;
            }
        }
        assertTrue(checked > 0);
        assertTrue(exact * 2 >= checked);
    }

    @Test
    void namesAndSymbolsAreUnique() {
        ElementTable table = ElementTableGenerator.generate(99L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        Set<String> names = new HashSet<>();
        Set<String> symbols = new HashSet<>();
        for (Element element : table.elements()) {
            assertTrue(names.add(element.key()));
            assertTrue(symbols.add(element.symbol()));
        }
    }

    @Test
    void markovResourceParsesAndGeneratesWords() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/data/elesora/rules/markov_en.json")) {
            assertNotNull(stream);
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            MarkovNames data = MarkovNames.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            Set<String> words = new HashSet<>();
            for (int i = 0; i < 120; i++) {
                words.add(MarkovNameGenerator.generate(data, 1234L, "test:" + i, words));
            }
            assertEquals(120, words.size());
            assertTrue(words.stream().allMatch(word -> word.matches("[a-z]+")));
        }
    }

    @Test
    void tableCodecRoundTrips() {
        ElementTable table = ElementTableGenerator.generate(314L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        var encoded = ElementTable.CODEC.encodeStart(NbtOps.INSTANCE, table).result().orElseThrow();
        ElementTable decoded = ElementTable.CODEC.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
        assertEquals(table, decoded);
    }

    @Test
    void manySeedsProduceHealthyWorlds() {
        for (long seed = 0; seed < 40; seed++) {
            long current = seed;
            ElementTable table = WorldTableFactory.generateHealthy(current,
                    PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRules.DEFAULT);
            assertTrue(WorldTableFactory.isHealthy(table,
                    CompoundGenerator.sample(table, 200), ThermoRules.DEFAULT),
                    () -> "unhealthy seed=" + current);
        }
    }

    @Test
    void tableSizeIsWithinBounds() {
        ElementTable table = ElementTableGenerator.generate(7L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        assertTrue(table.elements().size() >= 32);
        assertTrue(table.elements().size() <= 120);
    }
}
