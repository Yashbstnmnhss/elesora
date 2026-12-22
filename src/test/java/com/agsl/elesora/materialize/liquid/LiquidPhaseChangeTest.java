package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidPhaseChangeTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 3.0, 4, 2.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 5, 6.0, 6, 9.0, List.of(), false)));
    }

    private static final CompositionData SOLUTE = new CompositionData("A", List.of(new ElementCount(0, 1)));
    private static final CompositionData VOLATILE = new CompositionData("AB", List.of(
            new ElementCount(0, 1), new ElementCount(1, 1)));

    @Test
    void evaporationSelectsWholeVolatileSpecies() {
        var cell = new ContentCell(0.8, Map.of(SOLUTE, 2.0, VOLATILE, 3.0));
        var split = LiquidPhaseChange.split(table(), cell, key -> key.equals(VOLATILE) ? 0.5 : 0.0);
        assertEquals(Map.of(VOLATILE, 1.5), split.vapor());
        assertEquals(Map.of(SOLUTE, 2.0, VOLATILE, 1.5), split.remaining().moles());
        double share = LiquidLayers.volumeShare(table(), cell, VOLATILE);
        assertEquals(0.8 * (1.0 - 0.5 * share), split.remaining().volume(), 1.0e-10);
    }

    @Test
    void monoatomicUnitCanEvaporateWithoutChangingItsIdentity() {
        var cell = ContentCell.of(SOLUTE, 0.4, 0.5);
        var split = LiquidPhaseChange.split(table(), cell, key -> 0.9);
        assertEquals(0.36, split.vapor().get(SOLUTE), 1.0e-10);
        assertEquals(0.04, split.remaining().moles().get(SOLUTE), 1.0e-10);
        assertEquals(0.05, split.remaining().volume(), 1.0e-10);
    }

    @Test
    void boundedRateConservesSpeciesAtBothLimits() {
        var cell = ContentCell.of(VOLATILE, 0.75, 0.3);
        var all = LiquidPhaseChange.split(table(), cell, key -> 1.5);
        assertTrue(all.remaining().empty());
        assertEquals(cell.moles(), all.vapor());
        var none = LiquidPhaseChange.split(table(), cell, key -> -1.0);
        assertTrue(none.vapor().isEmpty());
        assertEquals(cell, none.remaining());
    }

    @Test
    void roundingCannotCreateVaporOrCondensate() {
        var cell = ContentCell.of(VOLATILE, 1e20, 0.5);
        assertTrue(LiquidPhaseChange.split(table(), cell, key -> 1e-20).vapor().isEmpty());
        assertTrue(LiquidPhaseChange.split(table(), cell, key -> Double.POSITIVE_INFINITY).vapor().isEmpty());
        var grid = new GasGrid();
        var gas = GasSubstance.of(table(), VOLATILE.identity());
        grid.inject(gas, 0.5, 0.5, 0.5, 1e20, 300);
        var collected = new LinkedHashMap<GasSubstance, Double>();
        assertEquals(0.0, grid.absorb(0.5, 0.5, 0.5, 1, gas.formula(), 1, collected));
        assertTrue(collected.isEmpty());
    }

    @Test
    void condensationDoesNotEraseSmallPositiveRemainder() {
        var grid = new GasGrid();
        var gas = GasSubstance.of(table(), VOLATILE.identity());
        grid.inject(gas, 0.5, 0.5, 0.5, 1.000001, 300);
        grid.absorb(0.5, 0.5, 0.5, 1, gas.formula(), 1);
        assertEquals(1e-6, grid.nodeAt(0, 0, 0).parts().get(gas).moles(), 1e-12);
    }

    @Test
    void fractionalCondensatePreservesVariantCounts() {
        var grid = new GasGrid();
        var gas = GasSubstance.of(table(), List.of(new ElementCount(0, 1, 1)));
        grid.inject(gas, 0.5, 0.5, 0.5, 1.2, 300.0);
        var collected = new LinkedHashMap<GasSubstance, Double>();
        for (int index = 1; index <= 3; index++) {
            grid.absorb(0.5, 0.5, 0.5, 1.0, gas.formula(), 0.4, collected);
            assertEquals(0.4 * index, collected.get(gas), 1.0e-10);
        }
        assertEquals(0.0, grid.absorb(0.5, 0.5, 0.5, 1.0, gas.formula(), 1.0), 1.0e-10);
    }

    @Test
    void debitedAcceptsExactRemovalAndRejectsMismatchOrInvalidAmounts() {
        var cell = new ContentCell(0.8, Map.of(SOLUTE, 2.0, VOLATILE, 3.0), 300.0);
        var remaining = cell.removeFraction(Map.of(VOLATILE, 1.5), 0.2);
        assertTrue(LiquidPhaseChange.debited(cell, remaining, Map.of(VOLATILE, 1.5)));
        assertFalse(LiquidPhaseChange.debited(cell, cell, Map.of(VOLATILE, 1.5)));
        assertFalse(LiquidPhaseChange.debited(cell,
                new ContentCell(0.0, Map.of(SOLUTE, 2.0), 300.0), Map.of()));
        assertFalse(LiquidPhaseChange.debited(cell, remaining, Map.of(VOLATILE, 0.0)));
        assertFalse(LiquidPhaseChange.debited(cell, remaining, Map.of(VOLATILE, -1.0)));
        assertFalse(LiquidPhaseChange.debited(cell, remaining, Map.of(VOLATILE, Double.NaN)));
        assertFalse(LiquidPhaseChange.debited(cell, remaining, Map.of(VOLATILE, Double.POSITIVE_INFINITY)));
        assertFalse(LiquidPhaseChange.debited(cell, remaining, Map.of(VOLATILE, 1.49)));
        var missing = new CompositionData("B", List.of(new ElementCount(1, 1)));
        assertFalse(LiquidPhaseChange.debited(cell, remaining, Map.of(missing, 1.0)));
    }

    @Test
    void fractionalLatentEnergyScalesWithTransferredAtoms() {
        var cell = ContentCell.of(VOLATILE, 0.4, 0.5);
        double small = LiquidPhaseChange.latentDelta(table(), cell, 0.02);
        assertTrue(small > 0.0);
        assertEquals(small * 2.0, LiquidPhaseChange.latentDelta(table(), cell, 0.04), 1.0e-10);
    }
}
