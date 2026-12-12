package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.MassAudit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

class MassAuditThresholdTest {
    private static final ResourceLocation CONTEXT = ResourceLocation.fromNamespaceAndPath("elesora", "test");

    @AfterEach
    void clear() {
        NumberProviders.clear();
    }

    @Test
    void defaultsWhenNoProviderIsLoaded() {
        assertEquals(0.05, MassAudit.conservedBand(CONTEXT), 1.0e-9);
        assertEquals(0.25, MassAudit.tolerance(CONTEXT), 1.0e-9);
    }

    @Test
    void providerOverridesAndResolvesDeterministically() {
        ResourceLocation conserved = ResourceLocation.fromNamespaceAndPath("elesora", "values/mass_audit_conserved");
        NumberProviders.set(Map.of(conserved, NumberProvider.of(JsonParser.parseString("0.07"))), Map.of());
        double first = MassAudit.conservedBand(CONTEXT);
        double second = MassAudit.conservedBand(CONTEXT);
        assertEquals(0.07, first, 1.0e-9);
        assertEquals(first, second);
        assertEquals(0.25, MassAudit.tolerance(CONTEXT), 1.0e-9);
    }
}
