package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.Solubility;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidVisualMatrixSpeciesTest {
    private static final long SEED = 1234L;

    private static ElementTable table() {
        return ElementTableGenerator.generate(SEED, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    private static double limit() {
        return FluidRules.get().mixing().polarityGap();
    }

    private static double gap(ElementTable table, CompositionData first,
                              CompositionData second) {
        return Math.abs(Solubility.polarityOf(table, first)
                - Solubility.polarityOf(table, second));
    }

    @Test
    void selectionFillsEverySampleFromMultiElementPool() {
        ElementTable table = table();
        LiquidVisualMatrixSpecies.Selection selection =
                LiquidVisualMatrixSpecies.choose(table);
        double limit = limit();

        assertNotNull(selection.immiscibleA());
        assertNotNull(selection.immiscibleB());
        assertTrue(gap(table, selection.immiscibleA(), selection.immiscibleB()) > limit,
                "immiscible pair must exceed the polarity gap");

        assertNotNull(selection.chainA());
        assertNotNull(selection.chainB());
        assertNotNull(selection.chainC());
        assertTrue(gap(table, selection.chainA(), selection.chainB()) <= limit,
                "chain A~B");
        assertTrue(gap(table, selection.chainB(), selection.chainC()) <= limit,
                "chain B~C");
        assertTrue(gap(table, selection.chainA(), selection.chainC()) > limit,
                "chain A!~C");

        assertNotNull(selection.miscibleA());
        assertNotNull(selection.miscibleB());
        assertNotNull(selection.outsider());
        assertTrue(gap(table, selection.miscibleA(), selection.miscibleB()) <= limit,
                "miscible pair must stay within the polarity gap");
        assertTrue(gap(table, selection.outsider(), selection.miscibleA()) > limit,
                "outsider must be immiscible with the first member");
        assertTrue(gap(table, selection.outsider(), selection.miscibleB()) > limit,
                "outsider must be immiscible with the second member");

        assertFalse(selection.fallback(), "a healthy table must not need the fallback pool");
        assertTrue(selection.poolSize() > table.elements().size(),
                "the primary pool must contain multi-element species");
        for (LiquidVisualMatrixPlan.Sample sample : LiquidVisualMatrixPlan.Sample.values()) {
            assertTrue(selection.supports(sample), "sample " + sample.id() + " unsupported");
        }
    }

    @Test
    void selectionIsDeterministicForTheSameTable() {
        ElementTable table = table();
        assertEquals(LiquidVisualMatrixSpecies.choose(table),
                LiquidVisualMatrixSpecies.choose(table));
        assertEquals(LiquidVisualMatrixSpecies.choose(table), LiquidVisualMatrixSpecies.choose(
                ElementTableGenerator.generate(SEED, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT)));
    }

    @Test
    void singleElementTableFallsBackToPureSpecies() {
        ElementTable full = table();
        ElementTable single = new ElementTable(full.seed(), List.of(full.elements().getFirst()));
        LiquidVisualMatrixSpecies.Selection selection =
                LiquidVisualMatrixSpecies.choose(single);
        assertTrue(selection.fallback(), "a table without multi-element options must report fallback");
        assertNull(selection.immiscibleA());
        assertNull(selection.chainA());
        assertNull(selection.miscibleA());
        assertFalse(selection.complete());
    }
}
