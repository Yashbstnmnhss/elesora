package com.agsl.elesora.presentation.client;

import com.agsl.elesora.platform.network.ElementTablePayload;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementTableStateTest {
    @AfterEach
    void reset() {
        ElementTableState.clear();
    }

    @Test
    void syncedTableBecomesReadable() {
        ElementTable table = ElementTableGenerator.generate(21L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        assertFalse(ElementTableState.ready());

        ElementTableState.accept(new ElementTablePayload(table));

        assertTrue(ElementTableState.ready());
        assertEquals(table.seed(), ElementTableState.table().seed());
        for (int index = 0; index < table.elements().size(); index++) {
            Element element = ElementTableState.element(index);
            assertEquals(table.at(index), element);
        }
    }

    @Test
    void missingIndexYieldsNull() {
        ElementTable table = ElementTableGenerator.generate(21L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        ElementTableState.accept(new ElementTablePayload(table));

        assertNull(ElementTableState.element(-1));
        assertNull(ElementTableState.element(table.elements().size()));
    }
}
