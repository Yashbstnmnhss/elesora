package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LiquidEquilibriumCacheTest {
    private static final CompositionData A = new CompositionData("A",
            List.of(new ElementCount(0, 1)));
    private static final CompositionData B = new CompositionData("B",
            List.of(new ElementCount(1, 1)));

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 8.0, 7.0, 6.0, 5.0, List.of(), false)));
    }

    private static FluidRules.Interaction rules(double chi) {
        return new FluidRules.Interaction(8.314, 100.0,
                List.of(new FluidRules.Interaction.Override("A", "B", chi)), 2.0);
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void cacheReusesResultsByCompositionTemperatureRulesAndHash() {
        ElementTable table = table();
        FluidContent content = new FluidContent(Map.of(A, 1.0, B, 1.0), 300.0);
        LiquidEquilibriumCache cache = new LiquidEquilibriumCache(8);
        LiquidEquilibrium.Result first = cache.solve(table, content, rules(5.0), 1L);
        LiquidEquilibrium.Result second = cache.solve(table, content, rules(5.0), 1L);
        assertEquals(first, second);
        assertEquals(first.phases().size(), second.phases().size());
        assertEquals(1, cache.stats().hits());
        assertEquals(1, cache.stats().misses());
        cache.solve(table, content, rules(5.0), 2L);
        assertEquals(2, cache.stats().misses());
        cache.solve(table, content, rules(0.5), 1L);
        assertEquals(3, cache.stats().misses());
        cache.solve(table, content.withTemperature(320.0), rules(5.0), 1L);
        assertEquals(4, cache.stats().misses());
        assertEquals(4, cache.size());
    }

    @Test
    void cacheEvictsOldestEntriesAndInvalidatesOnReload() {
        ElementTable table = table();
        FluidContent first = new FluidContent(Map.of(A, 1.0, B, 1.0), 300.0);
        LiquidEquilibriumCache cache = new LiquidEquilibriumCache(2);
        cache.solve(table, first, rules(5.0), 1L);
        cache.solve(table, first.withTemperature(310.0), rules(5.0), 1L);
        cache.solve(table, first.withTemperature(320.0), rules(5.0), 1L);
        assertEquals(2, cache.size());
        assertEquals(1, cache.stats().evictions());
        cache.solve(table, first.withTemperature(310.0), rules(5.0), 1L);
        assertEquals(1, cache.stats().hits());
        cache.invalidate();
        assertEquals(0, cache.size());
        cache.solve(table, first.withTemperature(310.0), rules(5.0), 1L);
        assertEquals(4, cache.stats().misses());
        assertThrows(IllegalArgumentException.class, () -> new LiquidEquilibriumCache(0));
    }
}
