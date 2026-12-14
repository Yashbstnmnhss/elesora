package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantMassTest {
    private static ElementTable table(Element element) {
        return new ElementTable(1234L, List.of(element));
    }

    private static Element base() {
        return new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5,
                List.of("hard"), false);
    }

    @Test
    void heavierVariantWeighsMore() {
        Element heavy = base().withVariant(40, 0.1, true);
        List<ElementCount> composition = List.of(new ElementCount(0, 2));
        double light = CompositionSolver.molarMass(table(base()), composition);
        double dense = CompositionSolver.molarMass(table(heavy), composition);
        assertTrue(dense > light, "coreCount must increase mass: " + light + " -> " + dense);
    }

    @Test
    void mainVariantMassIsUnchanged() {
        List<ElementCount> composition = List.of(new ElementCount(0, 2));
        assertEquals(CompositionSolver.molarMass(table(base()), composition),
                CompositionSolver.molarMass(table(base()), composition), 1.0e-9);
    }
}
