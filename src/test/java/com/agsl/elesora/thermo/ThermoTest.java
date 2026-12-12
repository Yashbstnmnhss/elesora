package com.agsl.elesora.thermo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

import net.minecraft.util.GsonHelper;

class ThermoTest {
    private static Compound firstCompound() {
        ElementTable table = ElementTableGenerator.generate(42L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        return CompoundGenerator.sample(table, 20).getFirst();
    }

    @Test
    void thermoResourceParses() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/data/elesora/rules/thermodynamics.json")) {
            assertNotNull(stream);
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            ThermoRules rules = ThermoRules.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            assertEquals(0.012, rules.gasConstant());
            assertTrue(TermRegistry.has("energy"));
        }
    }

    @Test
    void phaseChangesWithTemperature() {
        Compound compound = firstCompound();
        ThermoRules rules = ThermoRules.DEFAULT;
        assertEquals(Phase.GAS, PhaseResolver.resolve(compound, 1200.0, rules.standardPressure(), rules));
        assertEquals(Phase.PLASMA, PhaseResolver.resolve(compound, 20000.0, rules.standardPressure(), rules));
    }

    @Test
    void standardStateHasPhaseDiversity() {
        ElementTable table = com.agsl.elesora.substance.element.WorldTableFactory.generateHealthy(
                42L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT, ThermoRules.DEFAULT);
        ThermoRules rules = ThermoRules.DEFAULT;
        Set<Phase> phases = CompoundGenerator.sample(table, 200).stream()
                .limit(200)
                .map(c -> PhaseResolver.resolve(c, rules.standardTemperature(), rules.standardPressure(), rules))
                .collect(Collectors.toSet());
        assertTrue(phases.size() > 1, () -> "phases=" + phases);
    }

    @Test
    void higherEntropyLowersGibbsAtHighTemperature() {
        Compound compound = firstCompound();
        ThermoRules rules = ThermoRules.DEFAULT;
        Phase phase = PhaseResolver.resolve(compound, rules.standardTemperature(), rules.standardPressure(), rules);
        double low = FreeEnergy.gibbs(compound, phase, 300.0, rules);
        double high = FreeEnergy.gibbs(compound, phase, 600.0, rules);
        assertTrue(high < low);
    }

    @Test
    void equilibriumAndRateFollowRules() {
        ThermoRules rules = ThermoRules.DEFAULT;
        assertTrue(FreeEnergy.equilibriumConstant(-100.0, 300.0, rules) > 1.0);
        assertTrue(FreeEnergy.equilibriumConstant(100.0, 300.0, rules) < 1.0);
        assertTrue(FreeEnergy.rate(50.0, 600.0, rules) > FreeEnergy.rate(50.0, 300.0, rules));
    }

    @Test
    void customTermChangesComposition() {
        TermRegistry.register("test_constant", ctx -> 2.0);
        ThermoRules custom = new ThermoRules(
                293.0, 1.0, 8.314, 1000.0,
                List.of(new EnergyTerm("test_constant", 5.0)),
                List.of(), ThermoRules.DEFAULT.phaseEntropy(), ThermoRules.DEFAULT.phaseWeights()
        );
        Compound compound = firstCompound();
        assertEquals(10.0, FreeEnergy.enthalpy(compound, Phase.SOLID, custom));
    }
}
