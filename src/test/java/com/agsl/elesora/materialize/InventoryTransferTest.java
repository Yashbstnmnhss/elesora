package com.agsl.elesora.materialize;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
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

    @Test
    void rejectsTargetOverflowAndNegativeInventory() {
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, 1.0), Map.of(FIRST, Double.MAX_VALUE),
                Map.of(FIRST, Double.MAX_VALUE)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, Double.POSITIVE_INFINITY), Map.of(),
                Map.of(FIRST, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, -1.0), Map.of(), Map.of(FIRST, 0.5)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, 1.0), Map.of(FIRST, -0.25), Map.of(FIRST, 0.5)).isEmpty());
    }

    @Test
    void tinyAmountsMustBeRepresentableOnBothSides() {
        double tiny = 1.0e-12;
        var accepted = InventoryTransfer.plan(Map.of(FIRST, tiny), Map.of(), Map.of(FIRST, tiny)).orElseThrow();
        assertFalse(accepted.source().containsKey(FIRST));
        assertEquals(tiny, accepted.target().get(FIRST), 0.0);
        assertEquals(tiny, accepted.moved().get(FIRST), 0.0);
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, 1.0), Map.of(FIRST, 1.0e16),
                Map.of(FIRST, tiny)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(FIRST, 1.0), Map.of(),
                Map.of(FIRST, tiny)).isEmpty());
    }

    @Test
    void sameCountsDifferentStructureAndVariantsStayDistinctAcrossInputOrders() {
        SpeciesIdentity otherIngredient = new SpeciesIdentity(List.of(new ElementCount(1, 0, 1)), Optional.of(33L));
        Map<SpeciesIdentity, Double> sourceForward = new LinkedHashMap<>();
        sourceForward.put(FIRST, 2.0);
        sourceForward.put(SECOND, 2.0);
        sourceForward.put(VARIANT, 2.0);
        sourceForward.put(otherIngredient, 2.0);
        Map<SpeciesIdentity, Double> sourceReverse = new LinkedHashMap<>();
        sourceReverse.put(otherIngredient, 2.0);
        sourceReverse.put(VARIANT, 2.0);
        sourceReverse.put(SECOND, 2.0);
        sourceReverse.put(FIRST, 2.0);
        Map<SpeciesIdentity, Double> targetForward = new LinkedHashMap<>();
        targetForward.put(VARIANT, 0.5);
        targetForward.put(FIRST, 0.25);
        Map<SpeciesIdentity, Double> targetReverse = new LinkedHashMap<>();
        targetReverse.put(FIRST, 0.25);
        targetReverse.put(VARIANT, 0.5);
        Map<SpeciesIdentity, Double> requestForward = new LinkedHashMap<>();
        requestForward.put(SECOND, 1.5);
        requestForward.put(FIRST, 1.0);
        requestForward.put(VARIANT, 0.5);
        Map<SpeciesIdentity, Double> requestReverse = new LinkedHashMap<>();
        requestReverse.put(VARIANT, 0.5);
        requestReverse.put(FIRST, 1.0);
        requestReverse.put(SECOND, 1.5);
        var forward = InventoryTransfer.plan(sourceForward, targetForward, requestForward).orElseThrow();
        var reverse = InventoryTransfer.plan(sourceReverse, targetReverse, requestReverse).orElseThrow();
        assertEquals(forward, reverse);
        assertEquals(List.of(forward.source().keySet(), forward.target().keySet(), forward.moved().keySet()),
                List.of(reverse.source().keySet(), reverse.target().keySet(), reverse.moved().keySet()));
        assertEquals(Map.of(FIRST, 1.0, SECOND, 0.5, VARIANT, 1.5, otherIngredient, 2.0), forward.source());
        assertEquals(Map.of(FIRST, 1.25, SECOND, 1.5, VARIANT, 1.0), forward.target());
        assertEquals(Map.of(FIRST, 1.0, SECOND, 1.5, VARIANT, 0.5), forward.moved());
        assertEquals(2.0, sourceForward.get(SECOND));
        assertEquals(0.5, targetForward.get(VARIANT));
    }
}
