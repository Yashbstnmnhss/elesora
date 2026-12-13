package com.agsl.elesora.reaction;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoatingBarrierTest {
    @Test
    void bareSurfaceHasNoBarrier() {
        ReactionContext context = new ReactionContext(null, null, null, null, 600.0, 1.0, 0.0);
        assertEquals(1.0, context.barrierFactor(), 1.0e-9);
    }

    @Test
    void resistanceScalesRateDown() {
        ReactionContext context = new ReactionContext(null, null, null, null, 600.0, 1.0, 99.0);
        assertEquals(0.01, context.barrierFactor(), 1.0e-9);
    }

    @Test
    void resistanceIsAdditive() {
        ReactionContext context = new ReactionContext(null, null, null, null, 600.0, 1.0, 9.0);
        assertEquals(0.1, context.barrierFactor(), 1.0e-9);
    }
}
