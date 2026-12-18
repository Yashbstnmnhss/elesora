package com.agsl.elesora.refactor;

import com.agsl.elesora.materialize.InventoryTransfer;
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

class H1DropInventoryTransferEdgeTest {
    private static final SpeciesIdentity LIGHT = new SpeciesIdentity(
            List.of(new ElementCount(0, 0, 2)), Optional.of(11L));
    private static final SpeciesIdentity HEAVY = new SpeciesIdentity(
            List.of(new ElementCount(0, 0, 2)), Optional.of(22L));
    private static final SpeciesIdentity VARIANT = new SpeciesIdentity(
            List.of(new ElementCount(0, 7, 2)), Optional.of(11L));

    @Test
    void subnormalRequestIsRejectedWhenCreditIsNotRepresentable() {
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(),
                Map.of(LIGHT, Double.MIN_VALUE)).isEmpty(),
                "a subnormal amount cannot be represented as a positive credit against 1.0");
    }

    @Test
    void tinyButRepresentableRequestIsAccepted() {
        double amount = 1.0e-6;
        var plan = InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(),
                Map.of(LIGHT, amount)).orElseThrow();
        assertEquals(1.0 - amount, plan.source().get(LIGHT), 1.0e-15);
        assertEquals(amount, plan.target().get(LIGHT), 1.0e-15);
        assertEquals(amount, plan.moved().get(LIGHT), 1.0e-15);
    }

    @Test
    void overdrawByOneUlpIsRejected() {
        double available = 1.0;
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, available), Map.of(),
                Map.of(LIGHT, Math.nextUp(available))).isEmpty());
    }

    @Test
    void sameCompositionDifferentStructureStayIndependent() {
        var plan = InventoryTransfer.plan(Map.of(LIGHT, 2.0, HEAVY, 2.0), Map.of(),
                Map.of(LIGHT, 1.0)).orElseThrow();
        assertEquals(1.0, plan.source().get(LIGHT), 1.0e-15);
        assertEquals(2.0, plan.source().get(HEAVY), 1.0e-15);
        assertFalse(plan.target().containsKey(HEAVY));
        assertEquals(1.0, plan.moved().get(LIGHT), 1.0e-15);
    }

    @Test
    void variantAndMainStayIndependent() {
        var plan = InventoryTransfer.plan(Map.of(LIGHT, 2.0, VARIANT, 2.0), Map.of(),
                Map.of(VARIANT, 1.0)).orElseThrow();
        assertEquals(2.0, plan.source().get(LIGHT), 1.0e-15);
        assertEquals(1.0, plan.source().get(VARIANT), 1.0e-15);
        assertEquals(1.0, plan.moved().get(VARIANT), 1.0e-15);
    }

    @Test
    void inputOrderDoesNotChangeThePlan() {
        Map<SpeciesIdentity, Double> source = new LinkedHashMap<>();
        source.put(LIGHT, 4.0);
        source.put(HEAVY, 3.0);
        source.put(VARIANT, 2.0);
        Map<SpeciesIdentity, Double> requested = new LinkedHashMap<>();
        requested.put(VARIANT, 1.0);
        requested.put(LIGHT, 2.0);
        requested.put(HEAVY, 1.0);
        var first = InventoryTransfer.plan(source, Map.of(), requested).orElseThrow();
        Map<SpeciesIdentity, Double> reversed = new LinkedHashMap<>();
        List.copyOf(requested.entrySet()).reversed().forEach(entry -> reversed.put(entry.getKey(), entry.getValue()));
        var second = InventoryTransfer.plan(source, Map.of(), reversed).orElseThrow();
        assertEquals(first, second);
    }

    @Test
    void nonFiniteAndNullInputsAreRejected() {
        assertTrue(InventoryTransfer.plan(null, Map.of(), Map.of(LIGHT, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), null, Map.of(LIGHT, 1.0)).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(), null).isEmpty());
        assertTrue(InventoryTransfer.plan(Map.of(LIGHT, 1.0), Map.of(), Map.of()).isEmpty());
    }
}
