package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidDemoSamplesTest {
    private static ElementTable table() {
        return ElementTableGenerator.generate(4242L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    @Test
    void pureElementsCannotProvideThePolarityGap() {
        ElementTable table = table();
        assertTrue(FluidRules.get().mixing().polarityGap() > 0.0);
        for (int element = 0; element < table.elements().size(); element++) {
            assertEquals(0.0, LiquidDemoSamples.polarity(table,
                    List.of(new ElementCount(element, 2))), 0.0,
                    "a single element has no polarity difference");
        }
    }

    @Test
    void pairSelectionIsDeterministicAndAboveTheGap() {
        ElementTable table = table();
        var first = LiquidDemoSamples.immisciblePair(table).orElseThrow();
        var second = LiquidDemoSamples.immisciblePair(table).orElseThrow();
        assertEquals(first, second);
        assertEquals(2, first.size());
        for (var sample : first) {
            assertEquals(2, sample.size());
            assertTrue(sample.stream().allMatch(count -> count.count() > 0));
        }
        double gap = Math.abs(LiquidDemoSamples.polarity(table, first.get(0))
                - LiquidDemoSamples.polarity(table, first.get(1)));
        assertTrue(gap > FluidRules.get().mixing().polarityGap(),
                "selected pair must be immiscible by the polarity gap: " + gap);
    }

    @Test
    void missingOrTinyTableYieldsNoPair() {
        assertTrue(LiquidDemoSamples.immisciblePair(null).isEmpty());
        ElementTable single = new ElementTable(1L, List.of(table().elements().getFirst()));
        assertTrue(LiquidDemoSamples.immisciblePair(single).isEmpty());
    }
}
