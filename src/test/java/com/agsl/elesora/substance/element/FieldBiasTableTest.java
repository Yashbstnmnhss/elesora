package com.agsl.elesora.substance.element;

import com.agsl.elesora.binding.FieldSpec;
import com.agsl.elesora.thermo.ThermoRules;
import com.agsl.elesora.thermo.ThermoRulesFixture;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldBiasTableTest {
    private static double meanEnergy(ElementTable table) {
        double total = 0.0;
        for (Element element : table.elements()) {
            total += element.energy();
        }
        return total / table.elements().size();
    }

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

    @Test
    void netherBiasRaisesEnergyVersusNoBias() {
        ElementTable plain = WorldTableFactory.generateHealthy(4242L,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRulesFixture.RULES);
        ElementTable nether = WorldTableFactory.generateHealthy(4242L,
                Map.copyOf(FieldSpec.Holder.biasFor(
                        ResourceLocation.parse("minecraft:the_nether"))),
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRulesFixture.RULES);
        assertEquals(plain.elements().size(), nether.elements().size());
        assertTrue(meanEnergy(nether) > meanEnergy(plain),
                "nether energy bias must raise the mean: "
                        + meanEnergy(plain) + " -> " + meanEnergy(nether));
    }

    @Test
    void sameDimensionSameSeedIsIdentical() {
        Map<String, Double> bias = Map.copyOf(FieldSpec.Holder.biasFor(
                ResourceLocation.parse("minecraft:the_nether")));
        ElementTable left = WorldTableFactory.generateHealthy(4242L, bias,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRulesFixture.RULES);
        ElementTable right = WorldTableFactory.generateHealthy(4242L, bias,
                PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRulesFixture.RULES);
        assertEquals(left.elements(), right.elements());
    }
}
