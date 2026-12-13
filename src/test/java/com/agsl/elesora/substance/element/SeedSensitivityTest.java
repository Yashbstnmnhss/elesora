package com.agsl.elesora.substance.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.util.GsonHelper;

class SeedSensitivityTest {
    private static PeriodicLaw shippedLaw() throws Exception {
        try (InputStream stream = SeedSensitivityTest.class
                .getResourceAsStream("/data/elesora/rules/periodic_law.json")) {
            assertNotNull(stream, "periodic_law.json must ship with the mod");
            JsonElement json = GsonHelper.parse(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            return PeriodicLaw.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        }
    }

    private static ElementTable table(long seed, PeriodicLaw law) {
        return ElementTableGenerator.generate(seed, law, MarkovNames.DEFAULT);
    }

    private static List<Double> fields(ElementTable table) {
        List<Double> values = new ArrayList<>();
        for (Element element : table.elements()) {
            values.add(element.cohesion());
            values.add(element.reactivity());
            values.add(element.energy());
            values.add(element.affinity());
        }
        return values;
    }

    private static List<String> names(ElementTable table) {
        List<String> values = new ArrayList<>();
        for (Element element : table.elements()) {
            values.add(element.symbol() + '|' + element.key());
        }
        return values;
    }

    @Test
    void sameSeedIsReproducible() throws Exception {
        PeriodicLaw law = shippedLaw();
        assertEquals(fields(table(1234L, law)), fields(table(1234L, law)));
        assertEquals(names(table(1234L, law)), names(table(1234L, law)));
    }

    @Test
    void shippedLawFieldsFollowSeed() throws Exception {
        PeriodicLaw law = shippedLaw();
        List<Double> left = fields(table(1234L, law));
        List<Double> right = fields(table(9876L, law));
        int shared = Math.min(left.size(), right.size());
        int changed = 0;
        for (int i = 0; i < shared; i++) {
            if (!left.get(i).equals(right.get(i))) {
                changed++;
            }
        }
        assertTrue(changed > 0,
                "shipped periodic_law must make element fields depend on the seed; "
                        + "sizes=" + left.size() + "/" + right.size());
    }

    @Test
    void differentSeedsDiverge() throws Exception {
        PeriodicLaw law = shippedLaw();
        assertNotEquals(names(table(1234L, law)), names(table(9876L, law)),
                "element identity must depend on the world seed");
    }

    @Test
    void generatorEmitsMainVariant() throws Exception {
        ElementTable table = table(4242L, shippedLaw());
        for (Element element : table.elements()) {
            org.junit.jupiter.api.Assertions.assertTrue(element.coreCount() > 0,
                    "generator must attach a core count: " + element.symbol());
            org.junit.jupiter.api.Assertions.assertTrue(element.abundance() > 0.0);
            org.junit.jupiter.api.Assertions.assertTrue(element.stable());
        }
        assertEquals(table.elements(), table(4242L, shippedLaw()).elements());
    }

    @Test
    void elementCountStaysInBudget() throws Exception {
        ElementTable table = table(4242L, shippedLaw());
        assertFalse(table.elements().isEmpty());
        assertTrue(table.elements().size() >= 32 && table.elements().size() <= 120);
    }
}
