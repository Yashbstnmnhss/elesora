package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.compile.BindingSolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class BindingResolutionTest {
    @AfterEach
    void reset() {
        BindingRulesHolder.set(BindingRules.EMPTY);
    }

    @Test
    void noProjectionMeansNoComposition() {
        Binding binding = Binding.opaque(ResourceLocation.parse("minecraft:stone"), List.of());
        assertTrue(binding.opaque(), "without evidence there must be no binding");
        assertEquals("", binding.formula());
        assertEquals(0.0, binding.mass(), 0.0001);
        assertTrue(binding.projections().isEmpty());
        assertTrue(binding.composition().fractions().isEmpty());
    }

    @Test
    void projectionProfileIsPreserved() {
        ProjectionSpec projection = new ProjectionSpec("elesora:test_family",
                "elesora:item_tag", "#minecraft:planks", true, java.util.Map.of("reactivity", 6.0));
        BindingRules rules = new BindingRules(Observables.EMPTY, List.of(projection), List.of());
        assertEquals(List.of(), rules.validate());
        assertEquals(6.0, rules.projections().get(0).profile().get("reactivity"), 0.0001);
    }

    @Test
    void perItemFileOverridesProjections() {
        ItemBindingSpec spec = new ItemBindingSpec("elesora:stone_family", java.util.Map.of("cohesion", 8.0));
        BindingRulesHolder.set(new BindingRules(Observables.EMPTY, List.of(), List.of(), List.of(),
                java.util.Map.of(ResourceLocation.parse("minecraft:stone"), spec)));
        Binding binding = BindingSolver.resolve(ResourceLocation.parse("minecraft:stone"));
        assertEquals("elesora:stone_family", binding.family(),
                "per-item file must win before any tag projection");
        assertEquals(8.0, spec.profile().get("cohesion"), 0.0001);
    }

    @Test
    void bindingCarriesProjectionList() {
        Binding binding = Binding.of(ResourceLocation.parse("minecraft:oak_planks"),
                "elesora:planks_family", Bundle.of("elesora:planks_family", 1.0),
                "E2F", 41.8, List.of("elesora:planks_family"));
        assertEquals("elesora:planks_family", binding.family());
        assertEquals("E2F", binding.formula());
        assertEquals(41.8, binding.mass(), 0.0001);
        assertEquals(1.0, binding.fractionOf("elesora:planks_family"), 0.0001);
        assertTrue(!binding.opaque());
        assertTrue(!binding.mixture());
    }

    @Test
    void mixtureBindingExposesFractions() {
        Bundle bundle = Bundle.of("a", 0.7).scaled("b", 0.3);
        Binding binding = Binding.of(ResourceLocation.parse("minecraft:stone"),
                "elesora:stone_family", bundle, "A7B3", 50.0, List.of());
        assertTrue(binding.mixture());
        assertEquals(0.7, binding.fractionOf("a"), 0.0001);
        assertEquals(0.3, binding.fractionOf("b"), 0.0001);
    }
}
