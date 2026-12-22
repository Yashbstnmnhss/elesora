package com.agsl.elesora.materialize.liquid;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidRulesV1Test {
    @Test
    void v1DefaultsRoundTripAndMergePartialOverrides() {
        FluidRules defaults = FluidRules.CODEC.parse(JsonOps.INSTANCE, new JsonObject())
                .result().orElseThrow();
        assertEquals(FluidRules.DEFAULT, defaults);
        assertTrue(defaults.v1().world().finiteWaterDefault());
        assertTrue(defaults.v1().world().rejectLegacyWorlds());
        assertEquals(1.0, defaults.v1().world().sourceCellVolume(), 1.0e-9);
        assertEquals(1.0e-6, defaults.v1().trace().freezeMoles(), 1.0e-12);
        assertEquals(3, defaults.v1().waterRole().maxAdditional());
        assertEquals(0.2, defaults.v1().aqueous().minWaterLikeFraction(), 1.0e-12);
        assertEquals(800.0, defaults.v1().aqueous().maxTemperature(), 1.0e-12);

        JsonObject root = new JsonObject();
        JsonObject v1 = new JsonObject();
        JsonObject trace = new JsonObject();
        trace.addProperty("freeze_moles", 0.02);
        v1.add("trace", trace);
        root.add("v1", v1);
        FluidRules parsed = FluidRules.CODEC.parse(JsonOps.INSTANCE, root).result().orElseThrow();
        assertEquals(0.02, parsed.v1().trace().freezeMoles(), 1.0e-12);
        assertEquals(defaults.v1().trace().thawMoles(), parsed.v1().trace().thawMoles(), 1.0e-12);
        assertEquals(defaults.v1().waterRole(), parsed.v1().waterRole());
        assertEquals(defaults.v1().interaction(), parsed.v1().interaction());
    }
}
