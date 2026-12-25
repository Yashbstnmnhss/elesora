package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorPortionMathTest {
    private static final double EPS = 1.0e-12;
    private static final double[] QUANTITIES = {0.0, 0.1, 0.25, 0.5, 0.75, 1.0};
    private static final double[] REQUESTS = {0.0, 0.05, 0.1, 0.25, 0.5, 1.0, 2.0};
    private static final double[] CAPACITIES = {0.0, 0.2, 0.5, 1.0, 3.0};

    private static final CompositionData FIRST = new CompositionData("A",
            List.of(new ElementCount(0, 2)));
    private static final CompositionData SECOND = new CompositionData("B",
            List.of(new ElementCount(1, 1)));
    private static final CompositionData TRACE = new CompositionData("C",
            List.of(new ElementCount(2, 1)));

    private static double goldenPortion(double quantity, double request, double capacity) {
        return Math.min(quantity, Math.min(request, capacity));
    }

    private static double oldScalarSplit(double quantity, double request) {
        return Math.min(Math.max(0.0, request), quantity);
    }

    private static ContentCell goldenRemove(ContentCell source, double volume) {
        double quantity = source.volume();
        double taken = oldScalarSplit(quantity, volume);
        if (taken <= 0.0 || quantity <= 0.0) {
            return source;
        }
        double keep = 1.0 - taken / quantity;
        Map<CompositionData, Double> remaining = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : source.moles().entrySet()) {
            double amount = entry.getValue() * keep;
            if (amount > 0.0) {
                remaining.put(entry.getKey(), amount);
            }
        }
        return new ContentCell(quantity - taken, remaining, source.temperature());
    }

    private static SubstanceLiquidBlockEntity.Split goldenSplit(ContentCell source,
                                                                double volume) {
        double quantity = source.volume();
        double taken = oldScalarSplit(quantity, volume);
        if (taken <= 0.0 || source.empty()) {
            return new SubstanceLiquidBlockEntity.Split(ContentCell.EMPTY, source);
        }
        double keep = taken / quantity;
        Map<CompositionData, Double> portion = new LinkedHashMap<>();
        Map<CompositionData, Double> remaining = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : source.moles().entrySet()) {
            double part = entry.getValue() * keep;
            double rest = entry.getValue() - part;
            if (part > 0.0) {
                portion.put(entry.getKey(), part);
            }
            if (rest > 0.0) {
                remaining.put(entry.getKey(), rest);
            }
        }
        return new SubstanceLiquidBlockEntity.Split(
                new ContentCell(taken, portion, source.temperature()),
                new ContentCell(quantity - taken, remaining, source.temperature()));
    }

    private static void assertCellEquals(ContentCell expected, ContentCell actual) {
        assertEquals(expected.volume(), actual.volume(), EPS);
        assertEquals(expected.temperature(), actual.temperature(), EPS);
        assertEquals(expected.moles().keySet(), actual.moles().keySet());
        for (Map.Entry<CompositionData, Double> entry : expected.moles().entrySet()) {
            assertEquals(entry.getValue(), actual.moles().get(entry.getKey()), EPS);
        }
    }

    private static ContentCell mixture() {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(FIRST, 2.0);
        moles.put(SECOND, 1.0);
        moles.put(TRACE, 1.0e-12);
        return new ContentCell(0.5, moles, 320.0);
    }

    @Test
    void portionIsMinOfFiniteNonNegativeQuantityRequestAndCapacity() {
        for (double quantity : QUANTITIES) {
            for (double request : REQUESTS) {
                for (double capacity : CAPACITIES) {
                    double expected = goldenPortion(quantity, request, capacity);
                    assertEquals(expected, PortionMath.portion(quantity, request, capacity), EPS);
                    double taken = PortionMath.portion(quantity, request, capacity);
                    assertTrue(taken >= 0.0 && taken <= quantity);
                }
            }
        }
    }

    @Test
    void extractedScalarMatchesOldSplitForBothCallers() {
        for (double quantity : QUANTITIES) {
            for (double request : REQUESTS) {
                double positive = Math.max(0.0, request);
                assertEquals(oldScalarSplit(quantity, request),
                        PortionMath.portion(quantity, positive, LiquidVolume.FULL), 0.0);
                if (quantity > 0.0 && oldScalarSplit(quantity, request) > 0.0) {
                    assertEquals(oldScalarSplit(quantity, request) / quantity,
                            PortionMath.ratio(PortionMath.portion(quantity, positive,
                                    LiquidVolume.FULL), quantity), 0.0);
                }
            }
        }
    }

    @Test
    void removeMatchesGoldenProportionalRemainder() {
        ContentCell source = mixture();
        for (double request : REQUESTS) {
            assertCellEquals(goldenRemove(source, request), source.remove(request));
        }
        ContentCell exactlyFull = goldenRemove(source, source.volume());
        assertCellEquals(exactlyFull, source.remove(source.volume()));
        assertTrue(source.remove(source.volume()).empty());
        assertEquals(source, source.remove(0.0));
    }

    @Test
    void splitMatchesGoldenPortionAndResidual() {
        ContentCell source = mixture();
        for (double request : REQUESTS) {
            SubstanceLiquidBlockEntity.Split expected = goldenSplit(source, request);
            SubstanceLiquidBlockEntity.Split actual = SubstanceLiquidBlockEntity.split(source, request);
            assertCellEquals(expected.portion(), actual.portion());
            assertCellEquals(expected.remaining(), actual.remaining());
            assertEquals(source.totalMoles(),
                    actual.portion().totalMoles() + actual.remaining().totalMoles(), EPS);
            assertEquals(source.volume(),
                    actual.portion().volume() + actual.remaining().volume(), EPS);
        }
    }

    @Test
    void multiSpeciesShareOneRatioWithoutPerSpeciesTruncation() {
        ContentCell source = mixture();
        double request = 0.2;
        double taken = PortionMath.portion(source.volume(), request, LiquidVolume.FULL);
        double ratio = PortionMath.ratio(taken, source.volume());

        SubstanceLiquidBlockEntity.Split split = SubstanceLiquidBlockEntity.split(source, request);
        for (CompositionData species : source.moles().keySet()) {
            double expectedPortion = source.moles().get(species) * ratio;
            double expectedResidual = source.moles().get(species) - expectedPortion;
            assertEquals(expectedPortion, split.portion().moles().get(species), EPS);
            assertEquals(expectedResidual, split.remaining().moles().get(species), EPS);
            assertEquals(ratio,
                    split.portion().moles().get(species) / source.moles().get(species), EPS);
            assertEquals(1.0 - ratio,
                    split.remaining().moles().get(species) / source.moles().get(species), EPS);
        }
        assertEquals(1.0e-12 * ratio, split.portion().moles().get(TRACE), 1.0e-24);
        assertEquals(1.0e-12 * (1.0 - ratio), split.remaining().moles().get(TRACE), 1.0e-24);

        Map<CompositionData, Double> portionMoles = PortionMath.portionMoles(source.moles(), ratio);
        Map<CompositionData, Double> residualMoles =
                PortionMath.residualMoles(source.moles(), portionMoles);
        assertEquals(split.portion().moles(), portionMoles);
        assertEquals(split.remaining().moles(), residualMoles);

        ContentCell remaining = source.remove(request);
        for (CompositionData species : source.moles().keySet()) {
            assertEquals(1.0 - ratio,
                    remaining.moles().get(species) / source.moles().get(species), EPS);
        }
    }

    @Test
    void lastPortionTakesAllOfTheRemainingQuantity() {
        ContentCell source = mixture();
        SubstanceLiquidBlockEntity.Split last =
                SubstanceLiquidBlockEntity.split(source, source.volume() * 2.0);
        assertEquals(source, last.portion());
        assertTrue(last.remaining().empty());

        ContentCell afterFirst = SubstanceLiquidBlockEntity.split(source, 0.2).remaining();
        SubstanceLiquidBlockEntity.Split second =
                SubstanceLiquidBlockEntity.split(afterFirst, afterFirst.volume());
        assertEquals(afterFirst, second.portion());
        assertTrue(second.remaining().empty());
        assertEquals(source.totalMoles(),
                SubstanceLiquidBlockEntity.split(source, 0.2).portion().totalMoles()
                        + second.portion().totalMoles(), EPS);
    }
}
