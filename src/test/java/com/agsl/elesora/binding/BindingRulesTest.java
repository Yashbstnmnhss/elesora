package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.util.GsonHelper;

class BindingRulesTest {
    private static ProjectionSpec projection(String json) {
        return ProjectionSpec.CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(json)).result().orElseThrow();
    }

    private static AnchorSpec anchor(String json) {
        return AnchorSpec.decode(GsonHelper.parse(json)).result().orElseThrow();
    }

    private static BindingRules rules(List<ProjectionSpec> projections, List<AnchorSpec> anchors) {
        return new BindingRules(Observables.EMPTY, projections, anchors);
    }

    @Test
    void shippedObservablesParse() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/data/elesora/binding/observables.json")) {
            assertNotNull(stream, "observables.json must ship with the mod");
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            Observables observables = Observables.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
            assertTrue(observables.weights().size() >= 4, "expected several observable axes");
            assertTrue(observables.weights().containsKey("flammable"));
        }
    }

    @Test
    void validRulesProduceNoErrors() {
        BindingRules rules = rules(
                List.of(projection("""
                        {"id":"elesora:planks","type":"elesora:item_tag","tag":"#minecraft:planks"}
                        """)),
                List.of(anchor("""
                        {"id":"elesora:water","mode":"hard","require":[
                          {"type":"elesora:target_tag","tag":"#minecraft:water"},
                          {"type":"elesora:lacks_tag","tag":"volatile"}]}
                        """)));
        assertEquals(List.of(), rules.validate());
    }

    @Test
    void unknownProjectionTypeIsRejected() {
        BindingRules rules = rules(
                List.of(projection("""
                        {"id":"elesora:bad","type":"elesora:not_a_type","tag":"#minecraft:planks"}
                        """)),
                List.of());
        assertTrue(rules.validate().stream().anyMatch(e -> e.contains("unknown type")));
    }

    @Test
    void tagIsRequiredForTagProjections() {
        BindingRules rules = rules(
                List.of(projection("""
                        {"id":"elesora:no_tag","type":"elesora:item_tag","tag":""}
                        """)),
                List.of());
        assertTrue(rules.validate().stream().anyMatch(e -> e.contains("tag is required")));
    }

    @Test
    void unknownConstraintTypeIsRejected() {
        BindingRules rules = rules(List.of(), List.of(anchor("""
                {"id":"elesora:bad","mode":"soft","require":{"type":"elesora:explode"}}
                """)));
        assertTrue(rules.validate().stream().anyMatch(e -> e.contains("unknown constraint type")));
    }

    @Test
    void badAnchorModeIsRejected() {
        BindingRules rules = rules(List.of(), List.of(anchor("""
                {"id":"elesora:mode","mode":"sometimes","require":{"type":"elesora:has_tag","tag":"inert"}}
                """)));
        assertTrue(rules.validate().stream().anyMatch(e -> e.contains("mode must be")));
    }

    @Test
    void anchorWithoutRequireFailsToDecode() {
        assertTrue(AnchorSpec.decode(GsonHelper.parse("""
                {"id":"elesora:empty","mode":"soft"}
                """)).result().isEmpty());
    }

    @Test
    void nestedConstraintsAreWalked() {
        BindingRules rules = rules(List.of(), List.of(anchor("""
                {"id":"elesora:nested","mode":"hard","require":{
                  "type":"elesora:all_of",
                  "all_of":[
                    {"type":"elesora:has_tag","tag":"inert"},
                    {"type":"elesora:unknown_nested"}
                  ]
                }}
                """)));
        assertTrue(rules.validate().stream().anyMatch(e -> e.contains("unknown_nested")));
    }
}
