package com.agsl.elesora.refactor;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ExtractionRules;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.HeatCapacity;
import com.agsl.elesora.materialize.liquid.HeatConduction;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.materialize.liquid.LiquidReaction;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@ExtendWith(ThermoRulesExtension.class)
class RefactorStageDeltaTest {
    private static final double TOL = 1.0e-9;
    private static final ResourceLocation A = ResourceLocation.parse("elesora:r38_a");
    private static final ResourceLocation B = ResourceLocation.parse("elesora:r38_b");
    private static final FluidRules ORIGINAL_FLUID = FluidRules.get();
    private static final ExtractionRules ORIGINAL_EXTRACTION = ExtractionRules.Holder.get();

    private record Delta(Map<String, Double> species, Map<String, Double> elements, double heat) {
    }

    @AfterEach
    void restore() {
        FluidRules.set(ORIGINAL_FLUID);
        ExtractionRules.Holder.set(ORIGINAL_EXTRACTION);
        CompositionStore.clear();
    }

    @Test
    void meteringAdvanceDeltaIsOrderInvariant() {
        ElementTable table = table();
        List<ElementCount> countsA = List.of(new ElementCount(0, 2));
        List<ElementCount> countsB = List.of(new ElementCount(2, 2));
        CompositionStore.put(A, countsA);
        CompositionStore.put(B, countsB);
        CompositionData a = new CompositionData("A2", countsA);
        CompositionData b = new CompositionData("C2", countsB);
        ContentCell forward = new ContentCell(1.0, moles(a, 10.0, b, 10.0), 300.0);
        ContentCell backward = new ContentCell(1.0, moles(b, 10.0, a, 10.0), 300.0);
        ExtractionRules.Holder.set(new ExtractionRules(0.2, 1.0, 2.0));
        FluidRules.set(anchor(A, B, true));
        ContentCell advancedForward = LiquidReaction.react(null, null, forward, table);
        FluidRules.set(anchor(B, A, true));
        ContentCell advancedBackward = LiquidReaction.react(null, null, backward, table);
        Delta original = delta(table, forward, advancedForward);
        Delta swapped = delta(table, backward, advancedBackward);
        assertDeltaEquals("advance", original, swapped);
        assertEquals(0.0, sum(original.elements()), TOL, "advance must conserve elements");
        assertTrue(original.species().values().stream().anyMatch(value -> Math.abs(value) > TOL),
                "advance must actually move moles");
    }

    @Test
    void conductionMatchesHandCalculationAndIsOrderInvariant() {
        ElementTable table = table();
        CompositionData coldSpecies = species("X2", 0, 2);
        CompositionData hotSpecies = species("Y2", 1, 2);
        ContentCell cold = new ContentCell(0.5, Map.of(coldSpecies, 1.0), 300.0);
        ContentCell hot = new ContentCell(0.5, Map.of(hotSpecies, 2.0), 500.0);
        double rate = 0.4;
        double coldCapacity = HeatCapacity.of(table, cold);
        double hotCapacity = HeatCapacity.of(table, hot);
        double expectedCold = 300.0 + 200.0 * rate * hotCapacity / (coldCapacity + hotCapacity);
        double expectedHot = 500.0 - 200.0 * rate * coldCapacity / (coldCapacity + hotCapacity);
        HeatConduction.Pair original = HeatConduction.exchange(table, cold, hot, rate);
        HeatConduction.Pair swapped = HeatConduction.exchange(table, hot, cold, rate);
        assertEquals(expectedCold, original.first().temperature(), TOL, "hand calculation cold cell");
        assertEquals(expectedHot, original.second().temperature(), TOL, "hand calculation hot cell");
        Delta coldOriginal = delta(table, cold, original.first());
        Delta coldSwapped = delta(table, cold, swapped.second());
        Delta hotOriginal = delta(table, hot, original.second());
        Delta hotSwapped = delta(table, hot, swapped.first());
        assertDeltaEquals("conduction/cold", coldOriginal, coldSwapped);
        assertDeltaEquals("conduction/hot", hotOriginal, hotSwapped);
        assertEquals(0.0, coldOriginal.heat() + hotOriginal.heat(), TOL, "conduction conserves heat");
        assertTrue(coldOriginal.heat() > 0.0 && hotOriginal.heat() < 0.0,
                "heat must move from the hot cell to the cold cell");
    }

    @Test
    void relaxationDeltaIsOrderInvariant() {
        ElementTable table = table();
        ContentCell first = new ContentCell(0.5, Map.of(species("X2", 0, 2), 1.0), 300.0);
        ContentCell second = new ContentCell(0.5, Map.of(species("Y2", 1, 2), 2.0), 500.0);
        ContentCell third = new ContentCell(0.5, Map.of(species("Z2", 2, 2), 3.0), 400.0);
        double ambient = 320.0;
        double rate = 0.25;
        Map<String, Delta> forward = new TreeMap<>();
        for (ContentCell cell : List.of(first, second, third)) {
            forward.put(cellKey(cell), delta(table, cell, cell.relaxTo(ambient, rate)));
        }
        Map<String, Delta> reverse = new TreeMap<>();
        for (ContentCell cell : List.of(third, second, first)) {
            reverse.put(cellKey(cell), delta(table, cell, cell.relaxTo(ambient, rate)));
        }
        assertEquals(forward.keySet(), reverse.keySet(), "relaxation stage keys");
        for (String key : forward.keySet()) {
            assertDeltaEquals("relax/" + key, forward.get(key), reverse.get(key));
        }
        assertTrue(forward.values().stream().anyMatch(value -> Math.abs(value.heat()) > TOL),
                "relaxation must move heat");
    }

    @Test
    void physicalTemperatureGapIsNotAnOrderBias() {
        ElementTable table = table();
        ContentData coldCell = new ContentData("X2", 0, 1.0, 300.0);
        ContentData nearCell = new ContentData("Y2", 1, 1.0, 400.0);
        ContentData farCell = new ContentData("Y2", 1, 1.0, 500.0);
        HeatConduction.Pair near = HeatConduction.exchange(table, coldCell.cell(), nearCell.cell(), 0.25);
        HeatConduction.Pair far = HeatConduction.exchange(table, coldCell.cell(), farCell.cell(), 0.25);
        assertTrue(delta(table, coldCell.cell(), near.first()).heat()
                        < delta(table, coldCell.cell(), far.first()).heat(),
                "a larger physical temperature gap must transfer more heat");
    }

    @Test
    void sequentialConductionKeepsFirstNumericalOrderBiasAsEvidence() {
        ElementTable table = table();
        List<ContentCell> chain = List.of(
                new ContentCell(0.5, Map.of(species("X2", 0, 2), 1.0), 300.0),
                new ContentCell(0.5, Map.of(species("Y2", 1, 2), 1.0), 500.0),
                new ContentCell(0.5, Map.of(species("Z2", 2, 2), 1.0), 400.0));
        Map<String, ContentCell> original = conductChain(table, chain, List.of(0, 1, 1, 2));
        Map<String, ContentCell> swapped = conductChain(table, chain, List.of(1, 2, 0, 1));
        Map<String, Delta> originalDeltas = new TreeMap<>();
        Map<String, Delta> swappedDeltas = new TreeMap<>();
        for (ContentCell cell : chain) {
            String key = cellKey(cell);
            originalDeltas.put(key, delta(table, cell, original.get(key)));
            swappedDeltas.put(key, delta(table, cell, swapped.get(key)));
        }
        String found = null;
        for (String key : originalDeltas.keySet()) {
            if (!consistent(originalDeltas.get(key), swappedDeltas.get(key))) {
                found = key;
                break;
            }
        }
        String failing = found;
        assertNotNull(failing, "R38 evidence: sequential conduction must expose the recorded order bias");
        assertTrue(Math.abs(originalDeltas.get(failing).heat() - swappedDeltas.get(failing).heat()) > 1.0,
                () -> "numerical order bias at LiquidFieldTicker.conduct sequential stage cell "
                        + failing + "; original=" + originalDeltas.get(failing)
                        + " swapped=" + swappedDeltas.get(failing));
    }

    @Disabled("needs ServerLevel GameTest; see build/refactor-baseline/R38-report.md")
    @Test
    void serverTickerStagesRequireGameTest() {
        fail("evaporate, spread, reactWithReservoir, reservoir heat, reconcile and sync need ServerLevel");
    }

    private record ContentData(String formula, int elementIndex, double amount, double temperature) {
        ContentCell cell() {
            return new ContentCell(0.5, Map.of(species(formula, elementIndex, 2), amount), temperature);
        }
    }

    private static Map<String, ContentCell> conductChain(ElementTable table, List<ContentCell> chain,
                                                        List<Integer> pairs) {
        Map<String, ContentCell> current = new LinkedHashMap<>();
        for (ContentCell cell : chain) {
            current.put(cellKey(cell), cell);
        }
        double rate = HeatRules.Holder.get().conduction();
        for (int index = 0; index + 1 < pairs.size(); index += 2) {
            String left = cellKey(chain.get(pairs.get(index)));
            String right = cellKey(chain.get(pairs.get(index + 1)));
            HeatConduction.Pair pair = HeatConduction.exchange(table, current.get(left), current.get(right), rate);
            current.put(left, pair.first());
            current.put(right, pair.second());
        }
        return current;
    }

    private static FluidRules anchor(ResourceLocation first, ResourceLocation second, boolean retain) {
        FluidRules original = FluidRules.get();
        return new FluidRules(original.axes(), original.flow(), original.motion(), original.buoyancy(),
                original.fall(), original.canSwim(), original.canDrown(), original.anchors(),
                original.sounds(), original.effects(), original.evaporation(), original.condensation(),
                original.phase(), List.of(new FluidRules.ReactionAnchor(first.toString(), second.toString(),
                "hard", 24.0, 0.5, 0.5, "a", retain)), original.mixing(), original.immersion());
    }

    private static Element element(int index, double energy) {
        return new Element(index, 1, index + 1, "E" + index, "e" + index, 2,
                0.0, 2.0, 4.0, energy, List.of(), false);
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(element(0, 3.0), element(1, 5.0), element(2, 7.0)));
    }

    private static CompositionData species(String formula, int elementIndex, int count) {
        return new CompositionData(formula, List.of(new ElementCount(elementIndex, count)));
    }

    private static Map<CompositionData, Double> moles(CompositionData a, double na,
                                                     CompositionData b, double nb) {
        Map<CompositionData, Double> result = new LinkedHashMap<>();
        result.put(a, na);
        result.put(b, nb);
        return result;
    }

    private static Delta delta(ElementTable table, ContentCell before, ContentCell after) {
        Map<String, Double> left = byKey(before);
        Map<String, Double> right = byKey(after);
        Map<String, CompositionData> representatives = new TreeMap<>();
        for (CompositionData species : before.moles().keySet()) {
            representatives.put(species.canonicalKey(), species);
        }
        for (CompositionData species : after.moles().keySet()) {
            representatives.put(species.canonicalKey(), species);
        }
        TreeSet<String> keys = new TreeSet<>(left.keySet());
        keys.addAll(right.keySet());
        Map<String, Double> speciesDelta = new TreeMap<>();
        Map<String, Double> elementDelta = new TreeMap<>();
        for (String key : keys) {
            double difference = right.getOrDefault(key, 0.0) - left.getOrDefault(key, 0.0);
            speciesDelta.put(key, difference);
            for (ElementCount count : representatives.get(key).counts()) {
                elementDelta.merge(count.elementIndex() + ":" + count.variantId(),
                        count.count() * difference, Double::sum);
            }
        }
        double heat = HeatCapacity.of(table, after) * after.temperature()
                - HeatCapacity.of(table, before) * before.temperature();
        return new Delta(speciesDelta, elementDelta, heat);
    }

    private static Map<String, Double> byKey(ContentCell cell) {
        Map<String, Double> result = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            result.put(entry.getKey().canonicalKey(), entry.getValue());
        }
        return result;
    }

    private static String cellKey(ContentCell cell) {
        return byKey(cell).keySet().iterator().next();
    }

    private static double sum(Map<String, Double> values) {
        double total = 0.0;
        for (double value : values.values()) {
            total += value;
        }
        return total;
    }

    private static boolean consistent(Delta original, Delta swapped) {
        if (!original.species().keySet().equals(swapped.species().keySet())) {
            return false;
        }
        for (Map.Entry<String, Double> entry : original.species().entrySet()) {
            if (Math.abs(entry.getValue() - swapped.species().get(entry.getKey())) > TOL) {
                return false;
            }
        }
        if (!original.elements().keySet().equals(swapped.elements().keySet())) {
            return false;
        }
        for (Map.Entry<String, Double> entry : original.elements().entrySet()) {
            if (Math.abs(entry.getValue() - swapped.elements().get(entry.getKey())) > TOL) {
                return false;
            }
        }
        return Math.abs(original.heat() - swapped.heat()) <= TOL;
    }

    private static void assertDeltaEquals(String stage, Delta expected, Delta actual) {
        assertEquals(expected.species().keySet(), actual.species().keySet(), stage + " species keys");
        for (Map.Entry<String, Double> entry : expected.species().entrySet()) {
            assertEquals(entry.getValue(), actual.species().get(entry.getKey()), TOL,
                    stage + " species delta " + entry.getKey());
        }
        assertEquals(expected.elements().keySet(), actual.elements().keySet(), stage + " element keys");
        for (Map.Entry<String, Double> entry : expected.elements().entrySet()) {
            assertEquals(entry.getValue(), actual.elements().get(entry.getKey()), TOL,
                    stage + " element delta " + entry.getKey());
        }
        assertEquals(expected.heat(), actual.heat(), TOL, stage + " heat delta");
    }
}
