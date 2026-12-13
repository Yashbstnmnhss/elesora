package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidCellTest {
    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    @Test
    void addAcceptsUpToCapacityAndRejectsTheRest() {
        LiquidCell cell = LiquidCell.of(species(0, 2), 2.0, 0.5);
        LiquidCell.Transfer transfer = cell.add(species(1, 1), 4.0, 0.75, 1.0);
        assertEquals(1.0, transfer.cell().volume(), 1.0e-9);
        assertEquals(0.25, transfer.rejectedVolume(), 1.0e-9);
        assertEquals(4.0 / 3.0, transfer.rejectedMoles().get(species(1, 1)), 1.0e-9);
        assertEquals(8.0 / 3.0, transfer.cell().moles().get(species(1, 1)), 1.0e-9);
    }

    @Test
    void removeKeepsFractionsAndVolume() {
        LiquidCell cell = LiquidCell.of(species(0, 2), 2.0, 1.0);
        LiquidCell half = cell.remove(0.5);
        assertEquals(0.5, half.volume(), 1.0e-9);
        assertEquals(1.0, half.moles().get(species(0, 2)), 1.0e-9);
    }

    @Test
    void fractionsSumToOne() {
        LiquidCell cell = LiquidCell.of(species(0, 2), 2.0, 0.5)
                .add(species(1, 1), 2.0, 0.25, 1.0).cell();
        double total = 0.0;
        for (double fraction : cell.fractions().values()) {
            total += fraction;
        }
        assertEquals(1.0, total, 1.0e-9);
    }

    @Test
    void mixtureWeightsByMoles() {
        LiquidCell cell = LiquidCell.of(species(0, 2), 3.0, 0.5)
                .add(species(1, 1), 1.0, 0.25, 1.0).cell();
        Map<Integer, Integer> atoms = new java.util.TreeMap<>();
        for (ElementCount count : cell.mixture()) {
            atoms.put(count.elementIndex(), count.count());
        }
        assertEquals(6, atoms.get(0));
        assertEquals(1, atoms.get(1));
    }

    @Test
    void emptyCellRejectsEverything() {
        LiquidCell.Transfer transfer = LiquidCell.EMPTY.add(species(0, 1), 1.0, 1.0, 0.0);
        assertEquals(1.0, transfer.rejectedVolume(), 1.0e-9);
        assertTrue(transfer.cell().empty());
    }
}
