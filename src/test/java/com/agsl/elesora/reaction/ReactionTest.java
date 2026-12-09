package com.agsl.elesora.reaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.CompoundGenerator;
import com.agsl.elesora.element.ElementTable;
import com.agsl.elesora.element.ElementTableGenerator;
import com.agsl.elesora.element.MarkovNames;
import com.agsl.elesora.element.PeriodicLaw;
import com.agsl.elesora.thermo.ThermoHolder;

import net.minecraft.util.GsonHelper;

class ReactionTest {
    private static ReactionContext context(boolean catalyst) {
        ElementTable table = ElementTableGenerator.generate(42L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        List<Compound> compounds = CompoundGenerator.sample(table, 100);
        var thermo = ThermoHolder.get();
        Compound first = compounds.stream().filter(c -> c.composition().size() >= 2).findFirst().orElseThrow();
        Compound second = compounds.stream().filter(c -> c.composition().size() >= 2 && c != first).findFirst().orElseThrow();
        return new ReactionContext(table, first, second,
                thermo.standardTemperature(), thermo.standardPressure(), catalyst);
    }

    @Test
    void transformsResourceParses() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/data/elesora/rules/transforms.json")) {
            assertNotNull(stream);
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            TransformRules rules = TransformRules.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            assertEquals(6, rules.transforms().size());
            assertTrue(rules.transforms().get(0).operator() instanceof RuleOperator.Combine);
        }
    }

    @Test
    void operatorDispatchUsesCodec() {
        JsonElement json = JsonParser.parseString("{\"type\":\"split\"}");
        RuleOperator operator = RuleOperator.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertTrue(operator instanceof RuleOperator.Split);
    }

    @Test
    void predicateDispatchUsesCodec() {
        JsonElement json = JsonParser.parseString(
                "{\"type\":\"all_of\",\"terms\":[{\"type\":\"temperature\",\"min\":250.0},"
                        + "{\"type\":\"not\",\"predicate\":{\"type\":\"catalyst\",\"value\":true}}]}");
        RulePredicate predicate = RulePredicate.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertFalse(predicate.test(context(false)) == false);
        assertTrue(predicate.test(context(true)) == false);
    }

    @Test
    void catalystLowersActivationEnergy() {
        double without = ReactionEngine.evaluate(context(false)).stream()
                .filter(c -> c.templateId().equals("combine"))
                .findFirst().orElseThrow().activationEnergy();
        double with = ReactionEngine.evaluate(context(true)).stream()
                .filter(c -> c.templateId().equals("combine"))
                .findFirst().orElseThrow().activationEnergy();
        assertTrue(with <= without);
    }

    @Test
    void allTransformsProduceChannels() {
        List<ReactionChannel> channels = ReactionEngine.evaluate(context(false));
        assertEquals(6, channels.size(), "channels=" + channels.stream().map(ReactionChannel::templateId).toList());
        for (ReactionChannel channel : channels) {
            assertFalse(channel.products().isEmpty());
            assertFalse(channel.reactants().isEmpty());
        }
    }
}
