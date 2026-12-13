package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

class FormulaBiasTest {
    private static ElementTable table() {
        return ElementTableGenerator.generate(1234L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    @Test
    void elementsMaxCapsCandidateKinds() {
        ElementTable table = table();
        List<com.agsl.elesora.substance.compound.ElementCount> capped =
                CompositionSolver.solve(table, "elesora:test_family", Map.of(), null,
                        new FormulaBias(1, 0.0, 0.0, 0.0)).orElseThrow();
        assertTrue(capped.size() <= 1,
                "elementsMax must forbid candidates with more element kinds");
    }

    @Test
    void biasFromClassSpec() {
        ClassSpec spec = new ClassSpec(
                net.minecraft.resources.ResourceLocation.parse("elesora:test"),
                null, Map.of(), 4, 0.3, 0.2, -0.1);
        FormulaBias bias = FormulaBias.of(spec);
        assertEquals(4, bias.elementsMax());
        assertEquals(0.3, bias.hetero(), 1.0e-9);
        assertEquals(0.2, bias.chain(), 1.0e-9);
        assertEquals(-0.1, bias.ring(), 1.0e-9);
        assertTrue(bias.active());
        assertEquals(false, FormulaBias.of(null).active());
    }
}
