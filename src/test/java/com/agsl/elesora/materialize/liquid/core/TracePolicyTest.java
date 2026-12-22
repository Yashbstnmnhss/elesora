package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TracePolicyTest {
    private static CompositionData species(int element, int count) {
        return new CompositionData("T" + element, List.of(new ElementCount(element, count)));
    }

    @Test
    void freezeUsesBothLowThresholdsAndKeepsMaterial() {
        TracePolicy policy = new TracePolicy(0.01, 0.05, 0.1, 0.2);
        CompositionData solute = species(0, 1);
        CompositionData solvent = species(1, 1);
        FluidContent content = new FluidContent(Map.of(solute, 0.005, solvent, 1.0));
        Set<CompositionData> frozen = policy.update(Set.of(), content);
        assertTrue(frozen.contains(solute));
        assertFalse(frozen.contains(solvent));
        assertEquals(0.005, content.amounts().get(solute), 1.0e-12);
        assertEquals(2, content.atomMoles().size());
    }

    @Test
    void hysteresisRetainsFrozenStateBetweenLowAndHigh() {
        TracePolicy policy = new TracePolicy(0.01, 0.05, 0.1, 0.2);
        CompositionData solute = species(0, 1);
        CompositionData solvent = species(1, 1);
        Set<CompositionData> frozen = policy.update(Set.of(), new FluidContent(Map.of(solute, 0.005, solvent, 1.0)));
        assertTrue(frozen.contains(solute));
        frozen = policy.update(frozen, new FluidContent(Map.of(solute, 0.05, solvent, 1.0)));
        assertTrue(frozen.contains(solute));
        frozen = policy.update(frozen, new FluidContent(Map.of(solute, 0.12, solvent, 1.0)));
        assertTrue(frozen.contains(solute));
        frozen = policy.update(frozen, new FluidContent(Map.of(solute, 0.3, solvent, 1.0)));
        assertFalse(frozen.contains(solute));
        frozen = policy.update(frozen, new FluidContent(Map.of(solute, 0.05, solvent, 1.0)));
        assertFalse(frozen.contains(solute));
        frozen = policy.update(frozen, new FluidContent(Map.of(solute, 0.005, solvent, 1.0)));
        assertTrue(frozen.contains(solute));
    }

    @Test
    void initialAmountBetweenThresholdsStartsActive() {
        TracePolicy policy = new TracePolicy(0.01, 0.05, 0.1, 0.2);
        CompositionData solute = species(0, 1);
        CompositionData solvent = species(1, 1);
        Set<CompositionData> frozen = policy.update(Set.of(), new FluidContent(Map.of(solute, 0.05, solvent, 1.0)));
        assertTrue(frozen.isEmpty());
    }

    @Test
    void invalidThresholdsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new TracePolicy(0.1, 0.05, 0.01, 0.2));
        assertThrows(IllegalArgumentException.class, () -> new TracePolicy(-1.0, 0.05, 0.1, 0.2));
    }
}
