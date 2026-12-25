package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BindingDumpTest {
    @Test
    void comparesEveryElementVariantIndependently() {
        var expected = List.of(new ElementCount(3, 0, 2), new ElementCount(3, 1, 5));

        assertTrue(BindingDump.sameComposition(expected,
                List.of(new ElementCount(3, 1, 5), new ElementCount(3, 0, 2))));
        assertFalse(BindingDump.sameComposition(expected,
                List.of(new ElementCount(3, 0, 5), new ElementCount(3, 1, 2))));
        assertFalse(BindingDump.sameComposition(List.of(new ElementCount(3, 0, 2)),
                List.of(new ElementCount(3, 1, 2))));
        assertTrue(BindingDump.sameComposition(List.of(new ElementCount(3, 1, 5)),
                List.of(new ElementCount(3, 1, 2), new ElementCount(3, 1, 3))));
    }
}
