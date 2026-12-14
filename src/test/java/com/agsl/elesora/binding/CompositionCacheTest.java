package com.agsl.elesora.binding;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompositionCacheTest {
    @AfterEach
    void reset() {
        CompositionSolver.clear();
        CompositionSolver.stampRules(0L);
    }

    @Test
    void rulesStampPartitionsTheSolveCache() {
        ElementTable table = new ElementTable(1234L,
                List.of(new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5, List.of(), false)));
        CompositionSolver.clear();
        CompositionSolver.stampRules(11L);
        CompositionSolver.solve(table, "elesora:probe");
        int first = CompositionSolver.cachedCount();
        CompositionSolver.solve(table, "elesora:probe");
        assertEquals(first, CompositionSolver.cachedCount(),
                "same rules must reuse the cached solve");
        CompositionSolver.stampRules(12L);
        CompositionSolver.solve(table, "elesora:probe");
        assertTrue(CompositionSolver.cachedCount() > first,
                "a new rules stamp must not reuse the previous result");
    }
}
