package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactionTemplateTest {
    private static final CompositionData A = new CompositionData("A", List.of(new ElementCount(0, 1)));
    private static final CompositionData B = new CompositionData("B", List.of(new ElementCount(1, 1)));
    private static final CompositionData AB = new CompositionData("AB",
            List.of(new ElementCount(0, 1), new ElementCount(1, 1)));

    @Test
    void unbalancedTemplateIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ReactionTemplate(
                ResourceLocation.parse("elesora:bad").toString(),
                List.of(new ReactionTemplate.Component(A, 1)),
                List.of(new ReactionTemplate.Component(B, 1))));
    }

    @Test
    void balancedTemplateAppliesToLimitingReactantAndConservesAtoms() {
        ReactionTemplate template = new ReactionTemplate(
                ResourceLocation.parse("elesora:join").toString(),
                List.of(new ReactionTemplate.Component(A, 1),
                        new ReactionTemplate.Component(B, 1)),
                List.of(new ReactionTemplate.Component(AB, 1)));
        FluidContent content = new FluidContent(Map.of(A, 2.0, B, 1.0), 310.0);
        assertEquals(1.0, ReactionEngine.extentLimit(content, template), 1.0e-12);
        FluidContent result = ReactionEngine.apply(content, template, 2.0).orElseThrow();
        assertEquals(1.0, result.amounts().getOrDefault(A, 0.0), 1.0e-9);
        assertEquals(0.0, result.amounts().getOrDefault(B, 0.0), 1.0e-9);
        assertEquals(1.0, result.amounts().getOrDefault(AB, 0.0), 1.0e-9);
        assertEquals(310.0, result.temperature(), 1.0e-9);
        assertTrue(ReactionEngine.apply(content, template, 0.0).isEmpty());
    }
}
