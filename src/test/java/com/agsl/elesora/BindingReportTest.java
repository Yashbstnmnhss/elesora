package com.agsl.elesora;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.Bundle;

import net.minecraft.resources.ResourceLocation;

class BindingReportTest {
    private static final ResourceLocation TARGET = ResourceLocation.parse("minecraft:test");

    @Test
    void compositionIsSortedByFraction() {
        Bundle bundle = Bundle.normalize(Map.of("minor", 0.25, "major", 0.75));
        Binding binding = Binding.of(TARGET, "major", bundle, "F", 12.0, List.of("elesora:x"));

        assertEquals("75.0% major | 25.0% minor", Elesora.compositionText(binding));
    }

    @Test
    void emptyCompositionIsReported() {
        Binding binding = Binding.opaque(TARGET, List.of());

        assertEquals("(none)", Elesora.compositionText(binding));
    }

    @Test
    void statusSeparatesIgnoredOpaqueAndBound() {
        Binding bound = Binding.of(TARGET, "f", Bundle.of("f", 1.0), "F", 1.0, List.of());
        Binding opaque = Binding.opaque(TARGET, List.of());

        assertEquals("ignored (tag)", Elesora.statusText(bound, "tag"));
        assertEquals("opaque (no evidence)", Elesora.statusText(opaque, ""));
        assertEquals("bound", Elesora.statusText(bound, ""));
    }

    @Test
    void percentKeepsOneDecimal() {
        assertEquals("33.3%", Elesora.percent(1.0 / 3.0));
        assertEquals("100.0%", Elesora.percent(1.0));
    }
}
