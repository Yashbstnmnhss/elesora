package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SolubilityTest {
    private static final ReservoirRules.Solubility RULES =
            new ReservoirRules.Solubility(1.0, 1.0, 2000.0, 200.0, 8.314, 1.0, 0.0, 1.2,
                    List.of(), 300.0, 0.25);

    @Test
    void coDissolvedSpeciesFlipsRanking() {
        ElementTable table = table();
        CompositionData stiffPolar = species(0, 2);
        CompositionData looseNonpolar = species(3);
        CompositionData crowding = species(0);
        java.util.Map<CompositionData, Double> pair = java.util.Map.of(stiffPolar, 0.5,
                looseNonpolar, 0.5);
        double stiffAlone = Solubility.score(RULES, table, pair, stiffPolar, 320.0, 1.0);
        double looseAlone = Solubility.score(RULES, table, pair, looseNonpolar, 320.0, 1.0);
        assertTrue(stiffAlone > looseAlone);
        java.util.Map<CompositionData, Double> crowded = java.util.Map.of(stiffPolar, 0.2,
                looseNonpolar, 0.2, crowding, 0.6);
        double stiffCrowded = Solubility.score(RULES, table, crowded, stiffPolar, 320.0, 1.0);
        double looseCrowded = Solubility.score(RULES, table, crowded, looseNonpolar, 320.0,
                1.0);
        assertTrue(looseCrowded > stiffCrowded);
    }

    @Test
    void interactionGrowsWithPolarityMismatch() {
        ElementTable table = table();
        CompositionData polar = species(0, 1);
        CompositionData nonpolar = species(3);
        double normalized = Solubility.polarityOf(table, polar);
        double expected = Solubility.chiAt(RULES, 1.2 * normalized * normalized, 320.0);
        assertEquals(expected, Solubility.interaction(RULES, table, polar, nonpolar, 320.0),
                1.0e-9);
        assertEquals(0.0, Solubility.interaction(RULES, table, nonpolar, nonpolar, 320.0),
                1.0e-9);
        java.util.Map<CompositionData, Double> crowded = java.util.Map.of(polar, 0.0,
                nonpolar, 1.0);
        assertEquals(Math.exp(expected),
                Solubility.activityCoefficient(RULES, table, crowded, polar, 320.0), 1.0e-9);
        assertEquals(1.0,
                Solubility.activityCoefficient(RULES, table, crowded, nonpolar, 320.0),
                1.0e-9);
    }

    @Test
    void chiShrinksAsTemperatureRises() {
        ElementTable table = table();
        CompositionData polar = species(0, 1);
        CompositionData nonpolar = species(3);
        double cold = Solubility.interaction(RULES, table, polar, nonpolar, 300.0);
        double hot = Solubility.interaction(RULES, table, polar, nonpolar, 900.0);
        assertTrue(cold > hot);
        double base = 1.2 * Math.pow(Solubility.polarityOf(table, polar), 2);
        assertEquals(Solubility.chiAt(RULES, base, 300.0), cold, 1.0e-9);
        assertEquals(Solubility.chiAt(RULES, base, 900.0), hot, 1.0e-9);
    }

    @Test
    void temperatureFlipsSelectionRanking() {
        ElementTable table = temperatureTable();
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 0.0, 1.0, 4.0, List.of(), 300.0, 0.2);
        CompositionData mild = species(0, 1);
        CompositionData loose = species(0, 2);
        CompositionData crowding = species(0, 3);
        double mildPolarity = Solubility.polarityOf(table, mild);
        double loosePolarity = Solubility.polarityOf(table, loose);
        assertTrue(mildPolarity > loosePolarity);
        java.util.Map<CompositionData, Double> mixture = java.util.Map.of(mild, 0.1,
                loose, 0.1, crowding, 0.8);
        double coldMild = Solubility.score(rules, table, mixture, mild, 300.0, 0.0);
        double coldLoose = Solubility.score(rules, table, mixture, loose, 300.0, 0.0);
        double hotMild = Solubility.score(rules, table, mixture, mild, 5000.0, 0.0);
        double hotLoose = Solubility.score(rules, table, mixture, loose, 5000.0, 0.0);
        assertTrue(coldLoose > coldMild);
        assertTrue(hotMild > hotLoose);
    }

    @Test
    void polarAndNonpolarMediaPreferOppositeSpecies() {
        ElementTable table = table();
        CompositionData polar = species(0, 1);
        CompositionData nonpolar = species(0);
        double polarInWater = Solubility.of(RULES, metrics(table, polar), 300.0, 1.0);
        double nonpolarInWater = Solubility.of(RULES, metrics(table, nonpolar), 300.0, 1.0);
        double polarInOil = Solubility.of(RULES, metrics(table, polar), 300.0, 0.0);
        double nonpolarInOil = Solubility.of(RULES, metrics(table, nonpolar), 300.0, 0.0);
        assertTrue(polarInWater > nonpolarInWater);
        assertTrue(nonpolarInOil > polarInOil);
    }

    @Test
    void samePolarityIsSeparatedByCohesionNotPolarity() {
        ElementTable table = table();
        CompositionData loose = species(0, 1);
        CompositionData tight = species(0, 2);
        assertEquals(metrics(table, tight).polarity(), metrics(table, loose).polarity(),
                1.0e-9);
        double looseSolubility = Solubility.of(RULES, metrics(table, loose), 300.0, 1.0);
        double tightSolubility = Solubility.of(RULES, metrics(table, tight), 300.0, 1.0);
        assertTrue(looseSolubility > tightSolubility);
    }

    @Test
    void solubilityRisesWithTemperature() {
        ElementTable table = table();
        CompositionData polar = species(0, 1);
        double cold = Solubility.of(RULES, metrics(table, polar), 300.0, 1.0);
        double hot = Solubility.of(RULES, metrics(table, polar), 900.0, 1.0);
        assertTrue(hot > cold);
        assertTrue(hot <= 1.0);
    }

    @Test
    void mediumBlendsSolventPolarityWithTarget() {
        ElementTable table = table();
        CompositionData polarSolvent = species(0, 1);
        double solventPolarity = Solubility.polarityOf(table, polarSolvent);
        double blended = Solubility.mediumPolarity(table, polarSolvent, 0.0);
        assertEquals(solventPolarity / 2.0, blended, 1.0e-9);
        assertTrue(blended > 0.4);
        assertEquals(0.5, Solubility.mediumPolarity(table, polarSolvent, 1.0), 0.5);
    }

    @Test
    void mediumWeightsAllSpeciesByFraction() {
        ElementTable table = table();
        CompositionData polar = species(0, 1);
        CompositionData nonpolar = species(0, 2);
        double polarPolarity = Solubility.polarityOf(table, polar);
        double nonpolarPolarity = Solubility.polarityOf(table, nonpolar);
        java.util.Map<CompositionData, Double> mixed = java.util.Map.of(polar, 0.75,
                nonpolar, 0.25);
        assertEquals(polarPolarity * 0.75 + nonpolarPolarity * 0.25,
                Solubility.mixedPolarity(table, mixed), 1.0e-9);
        assertEquals((polarPolarity * 0.75 + nonpolarPolarity * 0.25) / 2.0,
                Solubility.mediumPolarity(table, mixed, 0.0), 1.0e-9);
    }

    @Test
    void mediumDifferenceFlipsWinner() {
        ElementTable table = table();
        CompositionData stiffPolar = species(0, 2);
        CompositionData looseNonpolar = species(3);
        double looseMedium = 0.5;
        double polarMedium = 1.0;
        double stiffAtLoose = Solubility.of(RULES, metrics(table, stiffPolar), 320.0,
                looseMedium);
        double looseAtLoose = Solubility.of(RULES, metrics(table, looseNonpolar), 320.0,
                looseMedium);
        double stiffAtPolar = Solubility.of(RULES, metrics(table, stiffPolar), 320.0,
                polarMedium);
        double looseAtPolar = Solubility.of(RULES, metrics(table, looseNonpolar), 320.0,
                polarMedium);
        assertTrue(looseAtLoose > stiffAtLoose);
        assertTrue(stiffAtPolar > looseAtPolar);
    }

    @Test
    void pairKeysUseElementCountsNotFormula() {
        ElementTable table = table();
        CompositionData target = new CompositionData("Q", List.of(
                new ElementCount(0, 1), new ElementCount(1, 1)));
        CompositionData impostor = new CompositionData("Q", List.of(
                new ElementCount(0, 2), new ElementCount(1, 1)));
        CompositionData partner = new CompositionData("Q", List.of(
                new ElementCount(3, 1)));
        ReservoirRules.Solubility.Pair pair = new ReservoirRules.Solubility.Pair(
                target.counts(), partner.counts(), 9.0, "", "", List.of(), List.of());
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(pair), 300.0, 0.25);
        assertEquals(Solubility.chiAt(rules, 9.0, 300.0),
                Solubility.interaction(rules, table, target, partner, 300.0), 1.0e-9);
        double estimated = 1.2 * Math.pow(
                Solubility.polarityOf(table, impostor)
                        - Solubility.polarityOf(table, partner), 2);
        assertEquals(Solubility.chiAt(rules, estimated, 300.0),
                Solubility.interaction(rules, table, impostor, partner, 300.0), 1.0e-9);
    }

    @Test
    void pairFormulaStaysAsFallback() {
        ElementTable table = table();
        CompositionData target = new CompositionData("Q", List.of(
                new ElementCount(0, 1), new ElementCount(1, 1)));
        CompositionData impostor = new CompositionData("Q", List.of(
                new ElementCount(0, 2), new ElementCount(1, 1)));
        CompositionData partner = new CompositionData("R", List.of(
                new ElementCount(3, 1)));
        ReservoirRules.Solubility.Pair pair = new ReservoirRules.Solubility.Pair(
                List.of(), List.of(), 4.0, "Q", "R", List.of(), List.of());
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(pair), 300.0, 0.25);
        double expected = Solubility.chiAt(rules, 4.0, 300.0);
        assertEquals(expected, Solubility.interaction(rules, table, target, partner, 300.0),
                1.0e-9);
        assertEquals(expected, Solubility.interaction(rules, table, impostor, partner,
                300.0), 1.0e-9);
    }

    @Test
    void pairKeysResolveAcrossSeeds() {
        ElementTable first = com.agsl.elesora.substance.element.ElementTableGenerator.generate(
                12345L, com.agsl.elesora.substance.element.PeriodicLaw.DEFAULT,
                com.agsl.elesora.substance.element.MarkovNames.DEFAULT);
        ElementTable second = com.agsl.elesora.substance.element.ElementTableGenerator.generate(
                98765L, com.agsl.elesora.substance.element.PeriodicLaw.DEFAULT,
                com.agsl.elesora.substance.element.MarkovNames.DEFAULT);
        int[] firstSlot = uniqueSlot(first, second, -1, -1, -1);
        if (firstSlot == null) {
            throw new AssertionError("no unique element slot shared by both seeds");
        }
        int[] secondSlot = uniqueSlot(first, second, firstSlot[0], firstSlot[1], -1);
        if (secondSlot == null) {
            throw new AssertionError("no second unique slot shared by both seeds");
        }
        ReservoirRules.Solubility.SpeciesKey firstKey = new ReservoirRules.Solubility.SpeciesKey(
                firstSlot[0], firstSlot[1], 0, 1);
        ReservoirRules.Solubility.SpeciesKey firstPartnerKey =
                new ReservoirRules.Solubility.SpeciesKey(secondSlot[0], secondSlot[1], 0, 1);
        ReservoirRules.Solubility.SpeciesKey secondPartnerKey =
                new ReservoirRules.Solubility.SpeciesKey(secondSlot[0], secondSlot[1], 0, 2);
        ReservoirRules.Solubility.Pair pair = new ReservoirRules.Solubility.Pair(
                List.of(), List.of(), 7.5, "", "",
                List.of(firstKey, firstPartnerKey), List.of(secondPartnerKey));
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(pair), 300.0, 0.25);
        CompositionData firstA = keyedSpecies(first, firstSlot, 1);
        CompositionData firstB = keyedSpecies(first, secondSlot, 1);
        CompositionData firstC = keyedSpecies(first, secondSlot, 2);
        CompositionData secondA = keyedSpecies(second, firstSlot, 1);
        CompositionData secondB = keyedSpecies(second, secondSlot, 1);
        CompositionData secondC = keyedSpecies(second, secondSlot, 2);
        double expected = Solubility.chiAt(rules, 7.5, 300.0);
        assertEquals(expected, Solubility.interaction(rules, first,
                mixture(firstA, firstB), firstC, 300.0), 1.0e-9);
        assertEquals(expected, Solubility.interaction(rules, second,
                mixture(secondA, secondB), secondC, 300.0), 1.0e-9);
    }

    @Test
    void unknownSpeciesDescriptorFallsBack() {
        ElementTable table = table();
        ReservoirRules.Solubility.SpeciesKey missing = new ReservoirRules.Solubility.SpeciesKey(
                42, 42, 0, 1);
        ReservoirRules.Solubility.Pair pair = new ReservoirRules.Solubility.Pair(
                List.of(), List.of(), 7.5, "", "", List.of(missing), List.of(missing));
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(pair), 300.0, 0.25);
        CompositionData left = species(0, 1);
        CompositionData right = species(3);
        double estimated = 1.2 * Math.pow(
                Solubility.polarityOf(table, left) - Solubility.polarityOf(table, right), 2);
        assertEquals(Solubility.chiAt(rules, estimated, 300.0),
                Solubility.interaction(rules, table, left, right, 300.0), 1.0e-9);
    }

    @Test
    void ambiguousSlotMatchesEveryCandidate() {
        ElementTable table = ambiguousTable();
        ReservoirRules.Solubility.SpeciesKey ambiguous =
                new ReservoirRules.Solubility.SpeciesKey(2, 13, 0, 1);
        ReservoirRules.Solubility.SpeciesKey partnerKey =
                new ReservoirRules.Solubility.SpeciesKey(3, 1, 0, 1);
        ReservoirRules.Solubility.Pair pair = new ReservoirRules.Solubility.Pair(
                List.of(), List.of(), 6.5, "", "",
                List.of(ambiguous), List.of(partnerKey));
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(pair), 300.0, 0.25);
        CompositionData lowSlot = species(1);
        CompositionData highSlot = species(2);
        CompositionData partner = species(3);
        CompositionData outside = species(0);
        double expected = Solubility.chiAt(rules, 6.5, 300.0);
        assertEquals(expected, Solubility.interaction(rules, table, lowSlot, partner, 300.0),
                1.0e-9);
        assertEquals(expected, Solubility.interaction(rules, table, highSlot, partner, 300.0),
                1.0e-9);
        double fallback = Solubility.chiAt(rules, 1.2 * Math.pow(
                Solubility.polarityOf(table, outside)
                        - Solubility.polarityOf(table, partner), 2), 300.0);
        assertEquals(fallback, Solubility.interaction(rules, table, outside, partner, 300.0),
                1.0e-9);
        assertTrue(Math.abs(expected - fallback) > 1.0e-6);
    }

    @Test
    void ternaryTermNeedsThirdSpecies() {
        ElementTable table = table();
        CompositionData polar = species(0, 1);
        CompositionData nonpolar = species(3);
        CompositionData crowding = species(0);
        ReservoirRules.Solubility binary = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(), 300.0, 0.25, 0.0);
        ReservoirRules.Solubility ternary = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(), 300.0, 0.25, 2.0);
        java.util.Map<CompositionData, Double> pair = java.util.Map.of(polar, 0.5,
                nonpolar, 0.5);
        assertEquals(Solubility.activityCoefficient(binary, table, pair, polar, 300.0),
                Solubility.activityCoefficient(ternary, table, pair, polar, 300.0), 1.0e-12);
        java.util.Map<CompositionData, Double> triple = java.util.Map.of(polar, 0.4,
                nonpolar, 0.3, crowding, 0.3);
        double binaryGamma = Solubility.activityCoefficient(binary, table, triple, polar,
                300.0);
        double ternaryGamma = Solubility.activityCoefficient(ternary, table, triple, polar,
                300.0);
        assertTrue(ternaryGamma > binaryGamma);
    }

    @Test
    void ternaryContributionMatchesFormula() {
        ElementTable table = table();
        CompositionData polar = species(0, 1);
        CompositionData nonpolar = species(3);
        CompositionData crowding = species(0);
        ReservoirRules.Solubility binary = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(), 300.0, 0.25, 0.0);
        ReservoirRules.Solubility ternary = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(), 300.0, 0.25, 2.0);
        java.util.Map<CompositionData, Double> triple = java.util.Map.of(polar, 0.4,
                nonpolar, 0.3, crowding, 0.3);
        double binaryLog = Math.log(Solubility.activityCoefficient(binary, table, triple,
                polar, 300.0));
        double ternaryLog = Math.log(Solubility.activityCoefficient(ternary, table, triple,
                polar, 300.0));
        double pointPolarity = Solubility.polarityOf(table, polar);
        double expected = 2.0
                * (pointPolarity - Solubility.polarityOf(table, nonpolar))
                * (pointPolarity - Solubility.polarityOf(table, crowding))
                * 0.3 * 0.3;
        assertEquals(expected, ternaryLog - binaryLog, 1.0e-9);
    }

    @Test
    void hildebrandChiFollowsElementData() {
        ElementTable table = table();
        ReservoirRules.Solubility.Hildebrand hildebrand =
                new ReservoirRules.Solubility.Hildebrand(100.0);
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(), 300.0, 0.25, 0.0, hildebrand);
        CompositionData mixed = species(0, 1);
        CompositionData pure = species(3);
        double deltaMixed = Solubility.delta(hildebrand, table, mixed);
        double deltaPure = Solubility.delta(hildebrand, table, pure);
        double expectedMixed = 0.5 * (Math.sqrt(5.0 * 1.0 / 20.0)
                + Math.sqrt(0.1 * 1.0 / 10.2));
        double expectedPure = Math.sqrt(0.1 * 1.0 / 10.2);
        assertEquals(expectedMixed, deltaMixed, 1.0e-9);
        assertEquals(expectedPure, deltaPure, 1.0e-9);
        double expected = 100.0 * Math.pow(deltaMixed - deltaPure, 2) / (8.314 * 300.0);
        assertEquals(expected, Solubility.interaction(rules, table, mixed, pure, 300.0),
                1.0e-9);
        assertTrue(rules.pairs().isEmpty());
        assertEquals(expected,
                Solubility.interaction(rules, table, pure, mixed, 300.0), 1.0e-9);
    }

    @Test
    void hildebrandScalesWithTemperature() {
        ElementTable table = table();
        ReservoirRules.Solubility.Hildebrand hildebrand =
                new ReservoirRules.Solubility.Hildebrand(100.0);
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(), 300.0, 0.25, 0.0, hildebrand);
        CompositionData mixed = species(0, 1);
        CompositionData pure = species(3);
        double cold = Solubility.interaction(rules, table, mixed, pure, 300.0);
        double hot = Solubility.interaction(rules, table, mixed, pure, 600.0);
        assertEquals(cold / 2.0, hot, 1.0e-9);
    }

    @Test
    void descriptorResolvesBeyondEightyCandidates() {
        java.util.List<Element> elements = new java.util.ArrayList<>();
        for (int index = 0; index < 80; index++) {
            elements.add(new Element(index, 2, 13, "E" + index, "e" + index, 2,
                    index * 0.01, 1.0, 4, 1.0, List.of(), false));
        }
        ElementTable table = new ElementTable(555L, elements);
        ReservoirRules.Solubility.SpeciesKey slot =
                new ReservoirRules.Solubility.SpeciesKey(2, 13, 0, 1);
        ReservoirRules.Solubility.Pair pair = new ReservoirRules.Solubility.Pair(
                List.of(), List.of(), 5.0, "", "", List.of(slot), List.of(slot));
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(pair), 300.0, 0.25);
        CompositionData late = new CompositionData("L", List.of(new ElementCount(79, 1)));
        CompositionData middle = new CompositionData("M", List.of(new ElementCount(70, 1)));
        double expected = Solubility.chiAt(rules, 5.0, 300.0);
        assertEquals(expected, Solubility.interaction(rules, table, late, middle, 300.0),
                1.0e-9);
        CompositionData wrongCount = new CompositionData("W", List.of(new ElementCount(79, 2)));
        double estimated = 1.2 * Math.pow(
                Solubility.polarityOf(table, wrongCount)
                        - Solubility.polarityOf(table, middle), 2);
        assertEquals(Solubility.chiAt(rules, estimated, 300.0),
                Solubility.interaction(rules, table, wrongCount, middle, 300.0), 1.0e-9);
    }

    @Test
    void descriptorAssignmentIsInjective() {
        ElementTable table = wideTable();
        ReservoirRules.Solubility.SpeciesKey unit =
                new ReservoirRules.Solubility.SpeciesKey(2, 13, 0, 1);
        ReservoirRules.Solubility.SpeciesKey doubled =
                new ReservoirRules.Solubility.SpeciesKey(2, 13, 0, 2);
        ReservoirRules.Solubility.Pair pair = new ReservoirRules.Solubility.Pair(
                List.of(), List.of(), 3.0, "", "", List.of(unit, doubled),
                List.of(new ReservoirRules.Solubility.SpeciesKey(3, 1, 0, 1)));
        ReservoirRules.Solubility rules = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(pair), 300.0, 0.25);
        CompositionData partner = new CompositionData("P", List.of(new ElementCount(2, 1)));
        CompositionData ok = new CompositionData("A", List.of(new ElementCount(1, 2),
                new ElementCount(0, 1)));
        CompositionData swapped = new CompositionData("B", List.of(new ElementCount(0, 2),
                new ElementCount(1, 1)));
        CompositionData duplicated = new CompositionData("C", List.of(new ElementCount(1, 3)));
        double expected = Solubility.chiAt(rules, 3.0, 300.0);
        assertEquals(expected, Solubility.interaction(rules, table, ok, partner, 300.0),
                1.0e-9);
        assertEquals(expected, Solubility.interaction(rules, table, swapped, partner, 300.0),
                1.0e-9);
        assertTrue(Solubility.interaction(rules, table, duplicated, partner, 300.0) != expected);
    }

    private static ElementTable wideTable() {
        return new ElementTable(556L, List.of(
                new Element(0, 2, 13, "A", "a", 2, 0.0, 1.0, 4, 1.0,
                        List.of(), false),
                new Element(1, 2, 13, "B", "b", 2, 0.5, 1.0, 4, 1.0,
                        List.of(), false),
                new Element(2, 3, 1, "C", "c", 2, 5.0, 1.0, 4, 1.0,
                        List.of(), false)));
    }

    @Test
    void warnsOnSeedDependentPairKeys() {
        ReservoirRules.Solubility.SpeciesKey slot =
                new ReservoirRules.Solubility.SpeciesKey(2, 13, 0, 1);
        ReservoirRules.Solubility.Pair indexed = new ReservoirRules.Solubility.Pair(
                List.of(new ElementCount(0, 1)), List.of(new ElementCount(1, 1)), 1.0,
                "", "", List.of(), List.of());
        ReservoirRules.Solubility.Pair formula = new ReservoirRules.Solubility.Pair(
                List.of(), List.of(), 1.0, "A", "B", List.of(), List.of());
        ReservoirRules.Solubility.Pair stable = new ReservoirRules.Solubility.Pair(
                List.of(), List.of(), 1.0, "", "", List.of(slot), List.of(slot));
        ReservoirRules.Solubility solubility = new ReservoirRules.Solubility(1.0, 1.0, 2000.0,
                200.0, 8.314, 1.0, 0.0, 1.2, List.of(indexed, formula, stable), 300.0, 0.25);
        ReservoirRules rules = new ReservoirRules(List.of(), solubility);
        assertEquals(2, ReservoirRules.warnings(rules).size());
    }

    private static ElementTable ambiguousTable() {
        return new ElementTable(999L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 1.0, 4, 1.0,
                        List.of(), false),
                new Element(1, 2, 13, "B", "b", 2, 0.0, 1.0, 4, 1.0,
                        List.of(), false),
                new Element(2, 2, 13, "C", "c", 2, 5.0, 1.0, 4, 1.0,
                        List.of(), false),
                new Element(3, 3, 1, "D", "d", 2, 5.0, 1.0, 4, 1.0,
                        List.of(), false)));
    }

    private static CompositionData mixture(CompositionData first, CompositionData second) {
        java.util.List<ElementCount> counts = new java.util.ArrayList<>(first.counts());
        counts.addAll(second.counts());
        return new CompositionData(first.formula() + second.formula(), counts);
    }

    private static CompositionData keyedSpecies(ElementTable table, int[] slot, int count) {
        int index = indexOf(table, slot[0], slot[1]);
        return new CompositionData("K", List.of(new ElementCount(index, count)));
    }

    private static int[] uniqueSlot(ElementTable first, ElementTable second,
                                    int skipPeriod, int skipGroup, int unused) {
        for (Element element : first.elements()) {
            if (element.period() == skipPeriod && element.group() == skipGroup) {
                continue;
            }
            if (uniqueIndex(first, element.period(), element.group()) < 0
                    || uniqueIndex(second, element.period(), element.group()) < 0) {
                continue;
            }
            return new int[]{element.period(), element.group()};
        }
        return null;
    }

    private static int indexOf(ElementTable table, int period, int group) {
        return uniqueIndex(table, period, group);
    }

    private static int uniqueIndex(ElementTable table, int period, int group) {
        int found = -1;
        for (int index = 0; index < table.elements().size(); index++) {
            Element element = table.at(index);
            if (element.period() != period || element.group() != group) {
                continue;
            }
            if (found >= 0) {
                return -1;
            }
            found = index;
        }
        return found;
    }

    private static CompoundMetrics metrics(ElementTable table, CompositionData species) {
        return CompoundMetrics.of(table, species.counts());
    }

    private static CompositionData species(int first, int second) {
        return new CompositionData("X", List.of(new ElementCount(first, 1),
                new ElementCount(second, 1)));
    }

    private static CompositionData species(int first) {
        return new CompositionData("X", List.of(new ElementCount(first, 1)));
    }

    private static ElementTable table() {
        return new ElementTable(4321L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 5.0, 4, 1.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 2, 5.0, 0.1, 4, 1.0,
                        List.of(), false),
                new Element(2, 1, 3, "C", "c", 2, 5.0, 5.0, 4, 1.0,
                        List.of(), false),
                new Element(3, 1, 4, "D", "d", 2, 0.0, 0.1, 4, 1.0,
                        List.of(), false)));
    }

    private static ElementTable temperatureTable() {
        return new ElementTable(777L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 1.0, 4, 1.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 2, 2.6467, 1.0, 4, 1.0,
                        List.of(), false),
                new Element(2, 1, 3, "C", "c", 2, 1.0714, 1.0, 4, 1.0,
                        List.of(), false),
                new Element(3, 1, 4, "D", "d", 2, 5.0, 1.0, 4, 1.0,
                        List.of(), false)));
    }
}
