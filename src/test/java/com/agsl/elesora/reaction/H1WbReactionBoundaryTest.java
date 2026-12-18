package com.agsl.elesora.reaction;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidReaction;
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
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbReactionBoundaryTest {
    private static final double EPS = 1.0e-9;

    private static ElementTable table() {
        return ElementTableGenerator.generate(123L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    private static Compound chain(ElementTable table) {
        return CompoundGenerator.createWithGraph(table,
                List.of(new ElementCount(0, 1), new ElementCount(1, 1)),
                new MoleculeGraph(List.of(
                        new Atom(0, 0, -2, 0, 0),
                        new Atom(1, 1, 2, 0, 0)),
                        List.of(new Bond(0, 1, 1.0))));
    }

    private static Compound branchy(ElementTable table) {
        return CompoundGenerator.createWithGraph(table,
                List.of(new ElementCount(2, 1), new ElementCount(3, 1), new ElementCount(4, 1)),
                new MoleculeGraph(List.of(
                        new Atom(0, 2, 0, 0, 0),
                        new Atom(1, 3, -2, 1, 0),
                        new Atom(2, 4, 2, 1, 0)),
                        List.of(new Bond(0, 1, 1.0), new Bond(0, 2, 1.0))));
    }

    private static ReactionContext context(ElementTable table, Compound first, Compound second,
                                           double temperature, double resistance) {
        var thermo = ThermoHolder.get();
        return new ReactionContext(table, first, second, null,
                ReactionEnvironment.fixed(temperature, thermo.standardPressure()), resistance);
    }

    private static ReactionContext context(ElementTable table, Compound first, Compound second,
                                           double temperature) {
        return context(table, first, second, temperature, 0.0);
    }

    private static Map<Integer, Integer> atomMap(List<ElementCount> counts) {
        Map<Integer, Integer> totals = new TreeMap<>();
        for (ElementCount count : counts) {
            totals.merge(count.elementIndex(), count.count(), Integer::sum);
        }
        return totals;
    }

    private static CompositionData species(String formula, ElementCount... counts) {
        return new CompositionData(formula, List.of(counts));
    }

    private static Map<CompositionData, Integer> orderedCoefficients(CompositionData[] species,
                                                                     int[] coefficients) {
        Map<CompositionData, Integer> result = new LinkedHashMap<>();
        for (int index = 0; index < species.length; index++) {
            result.put(species[index], coefficients[index]);
        }
        return result;
    }

    private static void assertFiniteNonNegative(Map<CompositionData, Double> moles) {
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            assertTrue(Double.isFinite(entry.getValue()), () -> "non-finite amount for " + entry.getKey());
            assertTrue(entry.getValue() >= 0.0, () -> "negative amount for " + entry.getKey());
        }
    }

    @Test
    void zeroInputProducesNoChannels() {
        ElementTable table = table();
        ReactionEnvironment environment = ReactionEnvironment.fixed(600.0, 1.0);

        List<ReactionChannel> noCompounds = ReactionEngine.evaluate(
                new ReactionContext(table, null, null, null, environment));
        List<ReactionChannel> onlySecond = ReactionEngine.evaluate(
                new ReactionContext(table, null, chain(table), null, environment));
        List<ReactionChannel> noTable = ReactionEngine.evaluate(
                new ReactionContext(null, null, null, null, environment));

        assertTrue(noCompounds.isEmpty());
        assertTrue(onlySecond.isEmpty());
        assertTrue(noTable.isEmpty());
        System.out.println("zero-input|noCompounds=" + noCompounds.size()
                + "|onlySecond=" + onlySecond.size()
                + "|noTable=" + noTable.size());
    }

    @Test
    void stoichiometricChannelsReconcileEveryElement() {
        ElementTable table = table();
        Compound first = chain(table);
        Compound second = branchy(table);
        ReactionContext context = context(table, first, second, 400.0);
        List<ReactionChannel> channels = ReactionEngine.evaluate(context);

        assertFalse(channels.isEmpty());
        Map<String, Compound> known = new TreeMap<>();
        known.put(first.formula(), first);
        known.put(second.formula(), second);

        List<String> observedKinds = new ArrayList<>();
        for (ReactionChannel channel : channels) {
            observedKinds.add(channel.kind());
            Map<Integer, Integer> reactantElements = new TreeMap<>();
            for (StoichEntry entry : channel.reactants()) {
                assertTrue(entry.coefficient() > 0);
                Compound compound = known.get(entry.formula());
                assertNotNull(compound, () -> "unexpected reactant " + entry.formula());
                for (ElementCount count : compound.composition()) {
                    reactantElements.merge(count.elementIndex(),
                            count.count() * entry.coefficient(), Integer::sum);
                }
            }
            for (StoichEntry entry : channel.products()) {
                assertTrue(entry.coefficient() > 0);
            }
            Map<Integer, Integer> productElements = atomMap(channel.productAtoms());
            assertEquals(reactantElements, atomMap(channel.reactantAtoms()),
                    () -> "reactant atom ledger mismatch for " + channel.kind());
            assertEquals(reactantElements, productElements,
                    () -> "element ledger mismatch for " + channel.kind()
                            + " " + channel.reactants() + " -> " + channel.products());
        }
        assertTrue(observedKinds.contains("formation"));
        ReactionChannel sample = channels.stream()
                .filter(channel -> channel.kind().equals("formation"))
                .findFirst()
                .orElseThrow();
        System.out.println("stoichiometry|kind=" + sample.kind()
                + "|reactants=" + sample.reactants()
                + "|products=" + sample.products()
                + "|reactantAtoms=" + atomMap(sample.reactantAtoms())
                + "|productAtoms=" + atomMap(sample.productAtoms())
                + "|channels=" + channels.size());
    }

    @Test
    void limitingReactantSetsExtentAndConservesElements() {
        CompositionData a = species("A", new ElementCount(0, 1));
        CompositionData b = species("B", new ElementCount(1, 1));
        CompositionData ab2 = species("AB2",
                new ElementCount(0, 1), new ElementCount(1, 2));
        Map<CompositionData, Integer> coefficients = orderedCoefficients(
                new CompositionData[]{a, b, ab2}, new int[]{-1, -2, 1});
        Map<CompositionData, Double> initial = new LinkedHashMap<>();
        initial.put(a, 3.0);
        initial.put(b, 2.0);

        Map<CompositionData, Double> advanced = LiquidReaction.advanceMoles(initial, coefficients, 1.0);
        assertEquals(1.0, advanced.get(ab2), EPS);
        assertEquals(2.0, advanced.get(a), EPS);
        assertEquals(0.0, advanced.getOrDefault(b, 0.0), EPS);

        Map<CompositionData, Double> capped = LiquidReaction.advanceMoles(initial, coefficients, 5.0);
        assertEquals(advanced, capped);

        ContentCell before = new ContentCell(1.0, initial, 300.0);
        ContentCell after = new ContentCell(1.0, advanced, 300.0);
        assertEquals(before.atomMoles(), after.atomMoles());
        System.out.println("limiting|reaction=A+2B->AB2|initial=" + initial
                + "|limiting=B|extent=1.0|product=" + advanced.get(ab2)
                + "|remainingA=" + advanced.get(a)
                + "|remainingB=" + advanced.getOrDefault(b, 0.0)
                + "|atoms=" + before.atomMoles());
    }

    @Test
    void sameInputReactionPlanIsDeterministic() {
        ElementTable table = table();
        Compound first = chain(table);
        Compound second = branchy(table);
        List<ReactionChannel> firstPlan = ReactionEngine.evaluate(context(table, first, second, 400.0));
        List<ReactionChannel> secondPlan = ReactionEngine.evaluate(context(table, first, second, 400.0));
        assertEquals(firstPlan, secondPlan);
        assertFalse(firstPlan.isEmpty());

        CompositionData a = species("A", new ElementCount(0, 1));
        CompositionData b = species("B", new ElementCount(1, 1));
        CompositionData p = species("P", new ElementCount(0, 1), new ElementCount(1, 1));
        CompositionData a2 = species("A2", new ElementCount(0, 2));
        CompositionData b2 = species("B2", new ElementCount(1, 2));

        var channelOne = new LiquidReaction.Channel(orderedCoefficients(
                new CompositionData[]{a, b, p}, new int[]{-1, -1, 1}), 1.0);
        var channelTwo = new LiquidReaction.Channel(orderedCoefficients(
                new CompositionData[]{a2, a}, new int[]{1, -2}), 1.0);
        var channelThree = new LiquidReaction.Channel(orderedCoefficients(
                new CompositionData[]{b2, b}, new int[]{1, -2}), 1.0);
        var channelOneReversed = new LiquidReaction.Channel(orderedCoefficients(
                new CompositionData[]{p, b, a}, new int[]{1, -1, -1}), 1.0);
        var channelTwoReversed = new LiquidReaction.Channel(orderedCoefficients(
                new CompositionData[]{a, a2}, new int[]{-2, 1}), 1.0);
        var channelThreeReversed = new LiquidReaction.Channel(orderedCoefficients(
                new CompositionData[]{b, b2}, new int[]{-2, 1}), 1.0);

        Map<CompositionData, Double> initial = new LinkedHashMap<>();
        initial.put(a, 4.0);
        initial.put(b, 4.0);
        Map<CompositionData, Double> initialReversed = new LinkedHashMap<>();
        initialReversed.put(b, 4.0);
        initialReversed.put(a, 4.0);

        Map<CompositionData, Double> forwards = LiquidReaction.advanceBatch(initial,
                List.of(channelOne, channelTwo, channelThree), Map.of());
        Map<CompositionData, Double> backwards = LiquidReaction.advanceBatch(initial,
                List.of(channelThree, channelTwo, channelOne), Map.of());
        Map<CompositionData, Double> reorderedKeys = LiquidReaction.advanceBatch(initialReversed,
                List.of(channelThreeReversed, channelOneReversed, channelTwoReversed), Map.of());

        assertEquals(forwards, backwards);
        assertEquals(forwards, reorderedKeys);
        assertFiniteNonNegative(forwards);
        assertEquals(2.0, forwards.get(p), EPS);
        assertEquals(1.0, forwards.get(a2), EPS);
        assertEquals(1.0, forwards.get(b2), EPS);
        assertEquals(0.0, forwards.getOrDefault(a, 0.0), EPS);
        assertEquals(0.0, forwards.getOrDefault(b, 0.0), EPS);
        ContentCell before = new ContentCell(1.0, initial, 300.0);
        assertEquals(before.atomMoles(), LiquidReaction.project(before, forwards).atomMoles());

        Map<CompositionData, Double> capacityForwards = LiquidReaction.advanceBatch(initial,
                List.of(channelOne, channelTwo, channelThree), Map.of(p, 0.5));
        Map<CompositionData, Double> capacityBackwards = LiquidReaction.advanceBatch(initial,
                List.of(channelThreeReversed, channelTwoReversed, channelOneReversed), Map.of(p, 0.5));
        assertEquals(capacityForwards, capacityBackwards);
        assertFiniteNonNegative(capacityForwards);
        assertTrue(capacityForwards.get(p) <= 0.5 + EPS);
        assertEquals(before.atomMoles(), LiquidReaction.project(before, capacityForwards).atomMoles());

        System.out.println("determinism|engineChannels=" + firstPlan.size()
                + "|coupled=" + forwards
                + "|coupledAtoms=" + before.atomMoles()
                + "|capacity=" + capacityForwards
                + "|capacityAtoms=" + LiquidReaction.project(before, capacityForwards).atomMoles());
    }

    @Test
    void coatingResistanceScalesRateWithoutChangingStoichiometry() {
        ElementTable table = table();
        Compound first = chain(table);
        Compound second = branchy(table);
        ReactionEnvironment environment = ReactionEnvironment.fixed(500.0, ThermoHolder.get().standardPressure());

        ReactionContext bareContext = new ReactionContext(table, first, second, null, environment, 0.0);
        ReactionContext coatedContext = new ReactionContext(table, first, second, null, environment, 1.0);
        ReactionContext heavyContext = new ReactionContext(table, first, second, null, environment, 9.0);
        ReactionContext negativeContext = new ReactionContext(table, first, second, null, environment, -4.0);

        assertEquals(1.0, bareContext.barrierFactor(), EPS);
        assertEquals(0.5, coatedContext.barrierFactor(), EPS);
        assertEquals(0.1, heavyContext.barrierFactor(), EPS);
        assertEquals(1.0, negativeContext.barrierFactor(), EPS);

        List<ReactionChannel> bare = ReactionEngine.evaluate(bareContext);
        List<ReactionChannel> coated = ReactionEngine.evaluate(coatedContext);
        List<ReactionChannel> heavy = ReactionEngine.evaluate(heavyContext);
        assertFalse(bare.isEmpty());
        assertEquals(bare.size(), coated.size());
        assertEquals(bare.size(), heavy.size());

        for (int index = 0; index < bare.size(); index++) {
            int channelIndex = index;
            ReactionChannel baseChannel = bare.get(index);
            ReactionChannel coatedChannel = coated.get(index);
            ReactionChannel heavyChannel = heavy.get(index);
            assertEquals(baseChannel.kind(), coatedChannel.kind());
            assertEquals(baseChannel.reactants(), coatedChannel.reactants());
            assertEquals(baseChannel.products(), coatedChannel.products());
            assertEquals(baseChannel.reactantAtoms(), coatedChannel.reactantAtoms());
            assertEquals(baseChannel.productAtoms(), coatedChannel.productAtoms());
            assertEquals(baseChannel.steps(), coatedChannel.steps());
            assertEquals(baseChannel.deltaG(), coatedChannel.deltaG());
            assertEquals(baseChannel.activationEnergy(), coatedChannel.activationEnergy());
            assertEquals(baseChannel.spontaneous(), coatedChannel.spontaneous());
            assertEquals(baseChannel.observables(), coatedChannel.observables());
            assertEquals(atomMap(baseChannel.reactantAtoms()), atomMap(baseChannel.productAtoms()));
            assertTrue(coatedChannel.rate() <= baseChannel.rate() + EPS);
            assertTrue(heavyChannel.rate() <= coatedChannel.rate() + EPS);
            assertTrue(Math.abs(coatedChannel.rate() - baseChannel.rate() * 0.5) <= 0.01,
                    () -> "coated rate mismatch at channel " + channelIndex);
            assertTrue(Math.abs(heavyChannel.rate() - baseChannel.rate() * 0.1) <= 0.01,
                    () -> "heavy rate mismatch at channel " + channelIndex);
        }

        List<ReactionChannel> coatingOnly = ReactionEngine.evaluate(
                new ReactionContext(table, null, null, null, environment, 9.0));
        assertTrue(coatingOnly.isEmpty());

        ReactionChannel sample = bare.stream()
                .filter(channel -> channel.kind().equals("formation"))
                .findFirst()
                .orElseThrow();
        int sampleIndex = bare.indexOf(sample);
        System.out.println("coating|kind=" + sample.kind()
                + "|reactants=" + sample.reactants()
                + "|products=" + sample.products()
                + "|atoms=" + atomMap(sample.reactantAtoms())
                + "|bareRate=" + sample.rate()
                + "|coatedRate=" + coated.get(sampleIndex).rate()
                + "|heavyRate=" + heavy.get(sampleIndex).rate()
                + "|coatingOnlyChannels=" + coatingOnly.size());
    }
}
