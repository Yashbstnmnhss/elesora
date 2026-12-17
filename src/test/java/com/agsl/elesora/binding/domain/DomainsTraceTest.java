package com.agsl.elesora.binding.domain;

import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DomainsTraceTest {
    @Test
    void markerAndBaseKeepDistinctVariants() {
        var base = List.of(new ElementCount(1, 2, 3));
        assertEquals(List.of(new ElementCount(1, 2, 3), new ElementCount(1, 4, 1)),
                Domains.trace(base, List.of(new ElementCount(1, 4, 9))));
        assertEquals(List.of(new ElementCount(1, 2, 4)), Domains.trace(base, base));
    }

    @Test
    void markerComesFromCurrentComposition() {
        List<ElementCount> base = List.of(new ElementCount(1, 2));
        List<ElementCount> current = List.of(new ElementCount(1, 2), new ElementCount(2, 3));

        assertEquals(List.of(new ElementCount(1, 2), new ElementCount(2, 1)),
                Domains.trace(base, current));
    }

    @Test
    void emptyCurrentKeepsBase() {
        List<ElementCount> base = List.of(new ElementCount(1, 2));
        assertEquals(base, Domains.trace(base, List.of()));
    }
}
