package com.agsl.elesora.binding;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompositionCacheTest {
    private static ElementTable table() {
        return new ElementTable(1234L,
                List.of(new Element(0, 1, 1, "X", "x", 2, 5, 5, 5, 5, List.of(), false)));
    }

    @AfterEach
    void reset() {
        CompositionSolver.clear();
        CompositionSolver.stampRules(0L);
        AxisMapHolder.set(AxisMap.EMPTY);
        ContinuityHolder.set(ContinuityRules.DEFAULT);
        NumberProviders.clear();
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

    @Test
    void axisContinuityAndProvidersPartitionTheSolveCache() {
        ElementTable table = table();
        CompositionSolver.stampRules(11L);
        CompositionSolver.solve(table, "elesora:probe");
        int base = CompositionSolver.cachedCount();
        CompositionSolver.solve(table, "elesora:probe");
        assertEquals(base, CompositionSolver.cachedCount(), "unchanged rules must hit cache");

        AxisMapHolder.set(new AxisMap(Map.of("reactivity", Map.of("energy", 1.0)), 0.08));
        CompositionSolver.solve(table, "elesora:probe");
        assertTrue(CompositionSolver.cachedCount() > base,
                "axis map revision must partition the cache");
        int afterAxis = CompositionSolver.cachedCount();

        ContinuityHolder.set(new ContinuityRules(0.5, 4, 0.35, 0.08, 0.05));
        CompositionSolver.solve(table, "elesora:probe");
        assertTrue(CompositionSolver.cachedCount() > afterAxis,
                "continuity revision must partition the cache");
        int afterContinuity = CompositionSolver.cachedCount();

        NumberProviders.set(Map.of(), Map.of());
        CompositionSolver.solve(table, "elesora:probe");
        assertTrue(CompositionSolver.cachedCount() > afterContinuity,
                "number provider revision must partition the cache");
    }
}
