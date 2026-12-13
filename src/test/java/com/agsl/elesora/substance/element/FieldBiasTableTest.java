package com.agsl.elesora.substance.element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.agsl.elesora.binding.FieldSpec;
import com.agsl.elesora.thermo.ThermoRules;

class FieldBiasTableTest {
    @BeforeEach
    void loadFields() {
        try (var stream = getClass().getResourceAsStream(
                "/data/elesora/binding/field/nether.json")) {
            FieldSpec.Holder.set(List.of(FieldSpec.decode(
                    com.google.gson.JsonParser.parseReader(
                            new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)))
                    .result().orElseThrow()));
        } catch (Exception error) {
            throw new RuntimeException(error);
        }
    }

    private static double meanEnergy(ElementTable table) {
        double total = 0.0;
        for (Element element : table.elements()) {
            total += element.energy();
        }
        return total / table.elements().size();
    }

    @Test
    void netherBiasRaisesEnergyVersusNoBias() {
        ElementTable plain = WorldTableFactory.generateHealthy(4242L,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRules.DEFAULT);
        ElementTable nether = WorldTableFactory.generateHealthy(4242L,
                "minecraft:the_nether", PeriodicLaw.DEFAULT, MarkovNames.DEFAULT,
                ThermoRules.DEFAULT);
        assertEquals(plain.elements().size(), nether.elements().size());
        assertTrue(meanEnergy(nether) > meanEnergy(plain),
                "nether energy bias must raise the mean: "
                        + meanEnergy(plain) + " -> " + meanEnergy(nether));
    }

    @Test
    void sameDimensionSameSeedIsIdentical() {
        ElementTable left = WorldTableFactory.generateHealthy(4242L,
                "minecraft:the_nether", PeriodicLaw.DEFAULT, MarkovNames.DEFAULT,
                ThermoRules.DEFAULT);
        ElementTable right = WorldTableFactory.generateHealthy(4242L,
                "minecraft:the_nether", PeriodicLaw.DEFAULT, MarkovNames.DEFAULT,
                ThermoRules.DEFAULT);
        assertEquals(left.elements(), right.elements());
    }
}
