package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidReactionTest {
    @Test
    void missingAnchorSpeciesWarnOnce() {
        FluidRules original = FluidRules.get();
        FluidRules temp = new FluidRules(original.axes(), original.flow(), original.motion(),
                original.buoyancy(), original.fall(), original.canSwim(), original.canDrown(),
                original.anchors(), original.sounds(), original.effects(), original.evaporation(),
                original.condensation(), original.phase(),
                List.of(new FluidRules.ReactionAnchor("elesora:test_missing_a",
                        "elesora:test_missing_b", "hard", 24.0, 0.05, 0.5, "a")),
                original.mixing(), original.immersion());
        try {
            FluidRules.set(temp);
            LiquidReaction.missingWarned().clear();
            ContentCell cell = ContentCell.of(new CompositionData("A2",
                    List.of(new ElementCount(0, 2))), 1.0, 1.0);
            LiquidReaction.matches(null, cell, cell);
            assertEquals(2, LiquidReaction.missingWarned().size());
            assertTrue(LiquidReaction.missingWarned().contains("elesora:test_missing_a"));
            LiquidReaction.matches(null, cell, cell);
            assertEquals(2, LiquidReaction.missingWarned().size());
        } finally {
            LiquidReaction.missingWarned().clear();
            FluidRules.set(original);
        }
    }
}
