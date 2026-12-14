package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.PorosityRules;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LiquidRulesTest {
    @Test
    void porosityDefaultsToEveryStructureKind() {
        PorosityRules rules = PorosityRules.CODEC.parse(JsonOps.INSTANCE, new JsonObject())
                .result().orElseThrow();
        assertEquals(5, rules.base().size());
        assertFalse(rules.base().containsKey(""));
    }

    @Test
    void reservoirDefaultsCoverWaterAndLava() {
        ReservoirRules rules = ReservoirRules.CODEC.parse(JsonOps.INSTANCE, new JsonObject())
                .result().orElseThrow();
        assertEquals(2, rules.reservoirs().size());
        assertEquals("#minecraft:water", rules.reservoirs().get(0).fluid());
        assertEquals("#minecraft:lava", rules.reservoirs().get(1).fluid());
    }
}
