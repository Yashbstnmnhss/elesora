package com.agsl.elesora.materialize.liquid;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DebugSceneRulesTest {
    @Test
    void defaultsComeFromTheDatapackRule() {
        DebugSceneRules rules = DebugSceneRules.CODEC.parse(
                        JsonOps.INSTANCE, new JsonObject())
                .getOrThrow();
        assertEquals("minecraft:stone", rules.floor());
        assertEquals("minecraft:stone", rules.wall());
        assertEquals("minecraft:air", rules.air());
        assertEquals("minecraft:oak_stairs", rules.container());
        assertTrue(rules.waterlogged());
        assertEquals(4, rules.interiorHeight());
        assertEquals(5, rules.wallHeight());
        assertEquals(2, rules.containers().size());
        assertEquals(0, rules.containers().getFirst().x());
        assertEquals(1, rules.containers().get(1).x());
        assertEquals(rules, DebugSceneRules.DEFAULT);
    }
}
