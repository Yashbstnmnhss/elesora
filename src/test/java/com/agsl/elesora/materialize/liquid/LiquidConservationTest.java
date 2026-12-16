package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidConservationTest {
    @Test
    void massShareSplitConservesVolumeAndMoles() {
        ElementTable table = table();
        ContentCell cell = ContentCell.of(species(0, 2), 2.0, 0.4)
                .add(species(1, 2), 3.0, 0.6, 1.0).cell();
        Map<CompositionData, Double> shares = LiquidLayers.volumeShares(table, cell);
        double splitVolume = 0.0;
        double splitMoles = 0.0;
        boolean differsFromMoleShare = false;
        for (Map.Entry<CompositionData, Double> entry : shares.entrySet()) {
            CompositionData species = entry.getKey();
            splitVolume += cell.volume() * entry.getValue();
            splitMoles += cell.moles().get(species);
            double moleShare = cell.moles().get(species) / cell.totalMoles();
            if (Math.abs(entry.getValue() - moleShare) > 1.0e-6) {
                differsFromMoleShare = true;
            }
        }
        assertEquals(cell.volume(), splitVolume, 1.0e-9);
        assertEquals(cell.totalMoles(), splitMoles, 1.0e-9);
        assertTrue(differsFromMoleShare);
    }

    @Test
    void addingToAFullCellReturnsTheWholeRemainder() {
        CompositionData first = species(0, 2);
        CompositionData second = species(1, 2);
        ContentCell full = new ContentCell(1.0, Map.of(first, 2.0), 350.0);
        ContentCell.Transfer transfer = full.add(second, 1.0, 0.5, 1.0);
        assertEquals(0.5, transfer.rejectedVolume(), 1.0e-9);
        assertEquals(1.0, transfer.rejectedMoles().get(second), 1.0e-9);
        assertEquals(full, transfer.cell());
        assertEquals(2.0, transfer.cell().totalMoles(), 1.0e-9);
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("S" + element, List.of(new ElementCount(element, count)));
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 1.0, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 9.0, 9.0, 6, 7.0,
                        List.of(), false)));
    }
}
