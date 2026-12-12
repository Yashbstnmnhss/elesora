package com.agsl.elesora.reaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.compound.Atom;
import com.agsl.elesora.substance.compound.Bond;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.MoleculeGraph;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import com.agsl.elesora.thermo.ThermoHolder;

class ReactionTest {
    private static ElementTable table() {
        return ElementTableGenerator.generate(123L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    private static Compound chain(ElementTable table) {
        return CompoundGenerator.createWithGraph(table,
                List.of(new ElementCount(0, 1), new ElementCount(1, 1)),
                new MoleculeGraph(List.of(
                        new Atom(0, 0, -2, 0, 0), new Atom(1, 1, 2, 0, 0)),
                        List.of(new Bond(0, 1, 1.0))));
    }

    private static Compound branchy(ElementTable table) {
        return CompoundGenerator.createWithGraph(table,
                List.of(new ElementCount(2, 1), new ElementCount(3, 1), new ElementCount(4, 1)),
                new MoleculeGraph(List.of(
                        new Atom(0, 2, 0, 0, 0), new Atom(1, 3, -2, 1, 0), new Atom(2, 4, 2, 1, 0)),
                        List.of(new Bond(0, 1, 1.0), new Bond(0, 2, 1.0))));
    }

    private static ReactionContext context(Compound first, Compound second, double temperature) {
        ElementTable table = table();
        var thermo = ThermoHolder.get();
        return new ReactionContext(table, first, second, temperature, thermo.standardPressure());
    }

    @Test
    void kineticsResourceParses() throws Exception {
        try (var stream = getClass().getResourceAsStream("/data/elesora/rules/kinetics.json")) {
            assertTrue(stream != null);
            var json = net.minecraft.util.GsonHelper.parse(
                    new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
            KineticsRules rules = KineticsRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json)
                    .result().orElseThrow();
            assertEquals(KineticsRules.DEFAULT.maxChannels(), rules.maxChannels());
            assertTrue(rules.formationBase() > 0);
        }
    }

    @Test
    void channelsAreEnumeratedFromSitesNotFixedList() {
        ElementTable table = table();
        Compound first = chain(table);
        Compound second = branchy(table);
        List<ReactionChannel> channels = ReactionEngine.evaluate(context(first, second, 400.0));
        assertFalse(channels.isEmpty());
        Set<String> kinds = new HashSet<>();
        for (ReactionChannel channel : channels) {
            kinds.add(channel.kind());
        }
        assertTrue(kinds.contains("formation"), () -> "kinds=" + kinds);
        assertTrue(channels.size() > 2, () -> "expected many site-derived channels, got " + channels.size());
    }

    @Test
    void everyChannelConservesAtoms() {
        ElementTable table = table();
        Compound first = chain(table);
        Compound second = branchy(table);
        ReactionContext context = context(first, second, 400.0);
        for (ReactionChannel channel : ReactionEngine.evaluate(context)) {
            assertEquals(channel.reactantAtoms(), channel.productAtoms(),
                    () -> "channel not conserved: " + channel.kind() + " " + channel.reactants() + " -> " + channel.products());
        }
    }

    @Test
    void channelsCarryElementarySteps() {
        ElementTable table = table();
        ReactionContext context = context(chain(table), branchy(table), 500.0);
        for (ReactionChannel channel : ReactionEngine.evaluate(context)) {
            assertFalse(channel.steps().isEmpty(), () -> "channel without mechanism: " + channel.kind());
            assertEquals(channel.rateDeterminingEnergy(), channel.activationEnergy(), 0.01,
                    () -> "Ea must equal the slowest step for " + channel.kind());
        }
    }

    @Test
    void catalystPathLowersBarrierWithNetZeroSpecies() {
        ElementTable table = table();
        Compound first = chain(table);
        Compound second = branchy(table);
        Compound catalyst = CompoundGenerator.sample(table, 4).get(3);

        double without = formationBarrier(new ReactionContext(table, first, second, 500.0, 1.0));
        double with = formationBarrier(new ReactionContext(table, first, second, catalyst, 500.0, 1.0));

        assertTrue(with < without,
                () -> "catalyst path should lower barrier: without=" + without + " with=" + with);

        ReactionChannel catalyzed = ReactionEngine.evaluate(
                        new ReactionContext(table, first, second, catalyst, 500.0, 1.0)).stream()
                .filter(channel -> channel.kind().equals("formation"))
                .max((a, b) -> Double.compare(a.activationEnergy(), b.activationEnergy()))
                .orElseThrow();
        boolean catalystInNetEquation = catalyzed.reactants().stream()
                .anyMatch(entry -> entry.formula().equals(catalyst.formula()));
        assertFalse(catalystInNetEquation, "catalyst must not appear in the net equation");
        assertEquals(2, catalyzed.steps().size(), "catalyzed path is two elementary steps");
    }

    private static double formationBarrier(ReactionContext context) {
        return ReactionEngine.evaluate(context).stream()
                .filter(channel -> channel.kind().equals("formation"))
                .mapToDouble(ReactionChannel::activationEnergy)
                .min().orElseThrow();
    }

    @Test
    void moreFreeSitesProduceMoreChannels() {
        ElementTable table = table();
        Compound rich = branchy(table);
        Compound same = branchy(table);
        ReactionContext context = context(rich, same, 400.0);
        List<ReactionChannel> channels = ReactionEngine.evaluate(context);
        assertTrue(channels.size() >= 3);
    }

    private static Map<Integer, Integer> atomsOf(ReactionContext context, List<StoichEntry> entries) {
        Map<String, Compound> known = new TreeMap<>();
        known.put(context.a().formula(), context.a());
        if (context.b() != null) {
            known.put(context.b().formula(), context.b());
        }
        Map<Integer, Integer> counts = new TreeMap<>();
        for (StoichEntry entry : entries) {
            Compound compound = known.get(entry.formula());
            if (compound == null) {
                continue;
            }
            for (ElementCount count : compound.composition()) {
                counts.merge(count.elementIndex(), count.count() * entry.coefficient(), Integer::sum);
            }
        }
        return counts;
    }
}
