package com.agsl.elesora.refactor;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.ThermoHolder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class H1Task6GasFormulaGroupingTest {
    private static final double TEMPERATURE = 300.0;
    private static final double MOLES_LEFT = 2.0;
    private static final double MOLES_RIGHT = 3.0;

    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "X", "x", 1, 2.0, 3.0, 4.0, 5.0,
                List.of(), false);
        Element second = new Element(1, 1, 2, "Y", "y", 2, 3.0, 4.0, 5.0, 6.0,
                List.of(), false);
        return new ElementTable(0L, List.of(first, second));
    }

    private static GasSubstance isomer(ElementTable table, long hash) {
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        GasSubstance base = GasSubstance.of(table, counts);
        return new GasSubstance(new SpeciesIdentity(counts, Optional.of(hash)),
                base.formula(), base.color(), base.density());
    }

    private static GasGrid gridWithBoth(ElementTable table, GasSubstance left, GasSubstance right) {
        GasGrid grid = new GasGrid();
        assertTrue(grid.inject(left, 0.5, 0.5, 0.5, MOLES_LEFT, TEMPERATURE));
        assertTrue(grid.inject(right, 0.5, 0.5, 0.5, MOLES_RIGHT, TEMPERATURE));
        return grid;
    }

    @Test
    void sameCountsDifferentStructureAreDistinctSpecies() {
        ElementTable table = table();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        assertEquals(left.counts(), right.counts());
        assertEquals(left.formula(), right.formula());
        assertNotEquals(left, right);
        assertNotEquals(left.hashCode(), right.hashCode());
        GasGrid grid = gridWithBoth(table, left, right);
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        assertEquals(2, node.parts().size());
        assertTrue(node.parts().containsKey(left));
        assertTrue(node.parts().containsKey(right));
        assertEquals(MOLES_LEFT, node.parts().get(left).moles(), 1.0e-9);
        assertEquals(MOLES_RIGHT, node.parts().get(right).moles(), 1.0e-9);
    }

    @Test
    void formulaReadingSumsBothIsomers() {
        ElementTable table = table();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        GasGrid grid = gridWithBoth(table, left, right);
        String formula = left.formula();
        Map<String, Double> species = grid.speciesAt(0.5, 0.5, 0.5, 1.0);
        assertEquals(1, species.size());
        assertEquals(MOLES_LEFT + MOLES_RIGHT, species.get(formula), 1.0e-9);
        assertEquals(formula, grid.dominantFormula(0.5, 0.5, 0.5, 1.0));
        double gasConstant = ThermoHolder.get().gasConstant();
        double volume = grid.freeVolumeAt(0, 0, 0);
        double pressureLeft = grid.partialPressureAt(0, 0, 0, left);
        double pressureRight = grid.partialPressureAt(0, 0, 0, right);
        assertEquals(MOLES_LEFT * gasConstant * TEMPERATURE / volume, pressureLeft, 1.0e-9);
        assertEquals(MOLES_RIGHT * gasConstant * TEMPERATURE / volume, pressureRight, 1.0e-9);
        assertEquals(pressureLeft + pressureRight,
                grid.partialPressure(0.5, 0.5, 0.5, 1.0, formula), 1.0e-9);
    }

    @Test
    void speciesSpecificPressureDoesNotIncludeOtherIsomer() {
        ElementTable table = table();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        GasGrid grid = gridWithBoth(table, left, right);
        double total = grid.partialPressure(0.5, 0.5, 0.5, 1.0, left.formula());
        double pressureLeft = grid.partialPressureAt(0, 0, 0, left);
        double pressureRight = grid.partialPressureAt(0, 0, 0, right);
        assertEquals(total, pressureLeft + pressureRight, 1.0e-9);
        assertTrue(Math.abs(total - pressureLeft) > 1.0e-6);
        assertTrue(Math.abs(total - pressureRight) > 1.0e-6);
    }

    @Test
    void absorbReportsPerSpeciesAndDoesNotDebitTheUntouchedIsomer() {
        ElementTable table = table();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        GasGrid grid = gridWithBoth(table, left, right);
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        double taken = grid.absorb(0.5, 0.5, 0.5, 1.0, left.formula(), 1.0, collected);
        assertEquals(1.0, taken, 1.0e-9);
        assertEquals(1, collected.size());
        GasSubstance debited = collected.keySet().iterator().next();
        assertEquals(left.formula(), debited.formula());
        assertTrue(debited.identity().structureHash().isPresent());
        GasSubstance untouched = debited.equals(left) ? right : left;
        assertEquals(MOLES_LEFT + MOLES_RIGHT - taken, grid.totalMoles(), 1.0e-9);
        assertTrue(grid.nodeAt(0, 0, 0).parts().containsKey(untouched));
        assertEquals(debited.equals(left) ? MOLES_LEFT - 1.0 : MOLES_RIGHT - 1.0,
                grid.nodeAt(0, 0, 0).parts().get(debited).moles(), 1.0e-9);
        assertEquals(debited.equals(left) ? MOLES_RIGHT : MOLES_LEFT,
                grid.nodeAt(0, 0, 0).parts().get(untouched).moles(), 1.0e-9);
    }

    @Test
    void absorbAcrossBothIsomersKeepsDistinctIdentities() {
        ElementTable table = table();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        GasGrid grid = gridWithBoth(table, left, right);
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        double requested = MOLES_LEFT + 0.5;
        double taken = grid.absorb(0.5, 0.5, 0.5, 1.0, left.formula(), requested, collected);
        assertEquals(requested, taken, 1.0e-9);
        assertEquals(2, collected.size());
        double summed = 0.0;
        for (double value : collected.values()) {
            summed += value;
        }
        assertEquals(requested, summed, 1.0e-9);
        Set<Long> hashes = collected.keySet().stream()
                .map(part -> part.identity().structureHash().orElseThrow())
                .collect(Collectors.toSet());
        assertEquals(2, hashes.size());
        assertTrue(hashes.contains(11L));
        assertTrue(hashes.contains(22L));
        assertEquals(MOLES_RIGHT - 0.5, grid.nodeAt(0, 0, 0).parts().get(right).moles(), 1.0e-9);
        assertFalse(grid.nodeAt(0, 0, 0).parts().containsKey(left));
    }

    @Test
    void absorbOrderFollowsIdentityNotPartialPressure() {
        ElementTable table = table();
        GasSubstance lowPressure = isomer(table, 11L);
        GasSubstance highPressure = isomer(table, 22L);
        GasGrid grid = new GasGrid();
        assertTrue(grid.inject(lowPressure, 0.5, 0.5, 0.5, 0.5, TEMPERATURE));
        assertTrue(grid.inject(highPressure, 0.5, 0.5, 0.5, 5.0, TEMPERATURE));
        double gasConstant = ThermoHolder.get().gasConstant();
        double volume = grid.freeVolumeAt(0, 0, 0);
        double lowPartial = grid.partialPressureAt(0, 0, 0, lowPressure);
        double highPartial = grid.partialPressureAt(0, 0, 0, highPressure);
        assertEquals(0.5 * gasConstant * TEMPERATURE / volume, lowPartial, 1.0e-9);
        assertEquals(5.0 * gasConstant * TEMPERATURE / volume, highPartial, 1.0e-9);
        assertTrue(highPartial > lowPartial);
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        grid.absorb(0.5, 0.5, 0.5, 1.0, lowPressure.formula(), 0.5, collected);
        assertEquals(1, collected.size());
        assertEquals(Optional.of(11L),
                collected.keySet().iterator().next().identity().structureHash());
    }

    @Test
    void depositBySpeciesDoesNotTouchOtherIsomer() {
        ElementTable table = table();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        GasGrid grid = gridWithBoth(table, left, right);
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(right, 1.0), TEMPERATURE));
        assertEquals(MOLES_LEFT, grid.nodeAt(0, 0, 0).parts().get(left).moles(), 1.0e-9);
        assertEquals(MOLES_RIGHT + 1.0, grid.nodeAt(0, 0, 0).parts().get(right).moles(), 1.0e-9);
    }
}
