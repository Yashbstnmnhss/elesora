package com.agsl.elesora.materialize;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryTransferTest {
    private static final SpeciesIdentity FIRST = new SpeciesIdentity(List.of(new ElementCount(0, 1, 2)), Optional.of(11L));
    private static final SpeciesIdentity SECOND = new SpeciesIdentity(List.of(new ElementCount(0, 1, 2)), Optional.of(22L));
    private static final SpeciesIdentity VARIANT = new SpeciesIdentity(List.of(new ElementCount(0, 2, 2)), Optional.of(11L));

    @Test
    void partialTransferKeepsIndependentSpeciesAndInputsUnchanged() {
        var source = Map.of(FIRST, 4.0, SECOND, 2.0, VARIANT, 1.0);
        var target = Map.of(FIRST, 1.0, SECOND, 0.25);
        var plan = InventoryTransfer.plan(source, target, Map.of(FIRST, 1.0, SECOND, 0.5)).orElseThrow();
        assertEquals(Map.of(FIRST, 3.0, SECOND, 1.5, VARIANT, 1.0), plan.source());
        assertEquals(Map.of(FIRST, 2.0, SECOND, 0.75), plan.target());
        assertEquals(4.0, source.get(FIRST));
        assertEquals(1.0, target.get(FIRST));
        assertEquals(plan, InventoryTransfer.plan(source, target, Map.of(SECOND, 0.5, FIRST, 1.0)).orElseThrow());
    }

    @Test
    void rejectsOverdrawNonfiniteAndUnrepresentableCredit() {
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, 1.0), Map.of(), Map.of(FIRST, 2.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, Double.NaN), Map.of(), Map.of(FIRST, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, 1.0), Map.of(FIRST, 1.0e30), Map.of(FIRST, 0.5)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, 1.0), Map.of(), Map.of(FIRST, 0.0)).isEmpty());
        assertFalse(InventoryTransfer.plan(Map.of(FIRST, 1.0), Map.of(), Map.of(FIRST, 1.0)).orElseThrow()
                .source().containsKey(FIRST));
    }
}
