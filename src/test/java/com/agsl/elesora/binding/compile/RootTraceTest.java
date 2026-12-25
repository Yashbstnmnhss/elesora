package com.agsl.elesora.binding.compile;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RootTraceTest {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }

    @Test
    void conversionCycleWithNaturalExitFindsSource() {
        var source = id("source");
        var packed = id("packed");
        var derived = id("derived");
        var parents = Map.of(packed, List.of(derived), derived, List.of(packed, source));
        assertEquals(source, Conservation.traceRoot(packed, source::equals,
                node -> parents.getOrDefault(node, List.of())));
    }

    @Test
    void multipleNaturalSourcesOrUnresolvedBranchHaveNoUniqueRoot() {
        var target = id("target");
        var source = id("source");
        var other = id("other");
        assertNull(Conservation.traceRoot(target, Set.of(source, other)::contains,
                node -> node.equals(target) ? List.of(source, other) : List.of()));
        assertNull(Conservation.traceRoot(target, source::equals,
                node -> node.equals(target) ? List.of(source, other) : List.of()));
    }

    @Test
    void closedCycleHasNoRoot() {
        var first = id("first");
        var second = id("second");
        assertNull(Conservation.traceRoot(first, node -> false,
                node -> node.equals(first) ? List.of(second) : List.of(first)));
    }
}
