package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

class CoefficientsTest {
    private static final ResourceLocation CONTEXT = ResourceLocation.fromNamespaceAndPath("elesora", "test");

    @AfterEach
    void clear() {
        NumberProviders.clear();
    }

    @Test
    void fallsBackWhenNoProviderIsLoaded() {
        assertEquals(0.02, Coefficients.value("volume_min", CONTEXT, 0.02), 1.0e-9);
        assertEquals(8, Coefficients.count("atoms_max", CONTEXT, 8));
    }

    @Test
    void valueOverrideIsDeterministic() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("elesora", "values/mass_min");
        NumberProviders.set(Map.of(id, NumberProvider.of(JsonParser.parseString("0.03"))), Map.of());
        double first = Coefficients.value("mass_min", CONTEXT, 0.01);
        double second = Coefficients.value("mass_min", CONTEXT, 0.01);
        assertEquals(0.03, first, 1.0e-9);
        assertEquals(first, second);
    }

    @Test
    void countOverrideIsRounded() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("elesora", "counts/atoms_max");
        NumberProviders.set(Map.of(), Map.of(id, NumberProvider.of(JsonParser.parseString("12"))));
        assertEquals(12, Coefficients.count("atoms_max", CONTEXT, 8));
    }
}
