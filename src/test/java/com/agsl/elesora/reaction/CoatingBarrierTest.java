package com.agsl.elesora.reaction;

import com.agsl.elesora.container.ReactionEnvironment;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoatingBarrierTest {
    private static ReactionContext context(double resistance) {
        return new ReactionContext(null, null, null, null,
                ReactionEnvironment.fixed(600.0, 1.0), resistance);
    }

    @Test
    void bareSurfaceHasNoBarrier() {
        ReactionContext context = context(0.0);
        assertEquals(1.0, context.barrierFactor(), 1.0e-9);
    }

    @Test
    void resistanceScalesRateDown() {
        ReactionContext context = context(99.0);
        assertEquals(0.01, context.barrierFactor(), 1.0e-9);
    }

    @Test
    void resistanceIsAdditive() {
        ReactionContext context = context(9.0);
        assertEquals(0.1, context.barrierFactor(), 1.0e-9);
    }
}
