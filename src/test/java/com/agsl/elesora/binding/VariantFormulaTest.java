package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VariantFormulaTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(new Element(0, 1, 1, "X", "x", 2,
                5, 5, 5, 5, List.of(), false)));
    }

    @Test
    void mainVariantHasNoSubscript() {
        assertEquals("X2", CompositionSolver.formula(table(),
                List.of(new ElementCount(0, 2))));
    }

    @Test
    void rareVariantShowsSubscript() {
        ElementTable table = table();
        var variant = table.variantView(0, 1);
        String expected = "X-" + (variant == null ? 1 : variant.coreCount());
        assertEquals(expected, CompositionSolver.formula(table,
                List.of(new ElementCount(0, 1, 1))));
    }
}
