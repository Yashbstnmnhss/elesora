package com.agsl.elesora.substance.element;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PeriodicLayoutTest {
    @Test
    void everyPeriodIsAFullFixedWidthRow() {
        ElementTable table = ElementTableGenerator.generate(11L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        List<PeriodicCell> cells = PeriodicLayout.layout(table);

        long filled = cells.stream().filter(c -> !c.placeholder()).count();
        assertEquals(table.elements().size(), filled);

        for (int period = 0; period < table.periods(); period++) {
            final int rowIndex = period;
            List<PeriodicCell> row = cells.stream().filter(c -> c.row() == rowIndex).toList();
            assertEquals(18, row.size(), () -> "period " + rowIndex + " is not full width");
            for (int column = 0; column < 18; column++) {
                final int col = column;
                assertEquals(1, row.stream().filter(c -> c.column() == col).count());
            }
        }
    }

    @Test
    void filledCellsHaveValidElementIndexes() {
        ElementTable table = ElementTableGenerator.generate(5L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        for (PeriodicCell cell : PeriodicLayout.layout(table)) {
            if (!cell.placeholder()) {
                assertTrue(cell.elementIndex() >= 0 && cell.elementIndex() < table.elements().size());
            }
        }
    }
}
