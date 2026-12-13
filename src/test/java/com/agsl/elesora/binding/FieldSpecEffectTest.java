package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;

import net.minecraft.resources.ResourceLocation;

class FieldSpecEffectTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");
    private static final ResourceLocation NETHER = ResourceLocation.parse("minecraft:the_nether");

    @BeforeEach
    void load() {
        FieldSpec.Holder.set(List.of(load("overworld"), load("nether"), load("end")));
    }

    @Test
    void abundanceDiffersPerDimension() {
        assertTrue(FieldSpec.Holder.abundanceFor(NETHER).containsKey("role:oxidizer"));
        assertTrue(FieldSpec.Holder.abundanceFor(NETHER).containsKey("tag:volatile"));
        assertTrue(FieldSpec.Holder.abundanceFor(OVERWORLD).containsKey("role:solvent"));
        assertTrue(!FieldSpec.Holder.abundanceFor(OVERWORLD).containsKey("role:oxidizer"));
    }

    @Test
    void sameTagWeighsDifferentlyPerDimension() {
        FieldSpec.Holder.set(List.of(
                new FieldSpec(ResourceLocation.parse("elesora:t_over"),
                        OVERWORLD, java.util.Map.of(), java.util.Map.of("tag:logs", 1.0), null),
                new FieldSpec(ResourceLocation.parse("elesora:t_nether"),
                        NETHER, java.util.Map.of(), java.util.Map.of("tag:logs", 2.0), null)));
        double overworld = FieldSpec.abundanceMultiplier(OVERWORLD, List.of(), List.of("logs"));
        double nether = FieldSpec.abundanceMultiplier(NETHER, List.of(), List.of("logs"));
        assertEquals(1.0, overworld, 1.0e-9);
        assertEquals(2.0, nether, 1.0e-9);
        assertEquals(nether, FieldSpec.abundanceMultiplier(NETHER, List.of(), List.of("logs")),
                1.0e-9, "same dimension must be deterministic");
    }

    @Test
    void abundanceMultiplierIsPerDimension() {
        assertEquals(1.6, FieldSpec.abundanceMultiplier(NETHER,
                List.of("oxidizer"), List.of()), 1.0e-9);
        assertEquals(1.0, FieldSpec.abundanceMultiplier(OVERWORLD,
                List.of("oxidizer"), List.of()), 1.0e-9);
        assertEquals(1.4, FieldSpec.abundanceMultiplier(NETHER,
                List.of(), List.of("volatile")), 1.0e-9);
        assertEquals(1.0, FieldSpec.abundanceMultiplier(NETHER,
                List.of(), List.of()), 1.0e-9);
    }

    @Test
    void biasIsDeterministicPerDimension() {
        assertEquals(FieldSpec.Holder.biasFor(NETHER), FieldSpec.Holder.biasFor(NETHER));
        assertEquals(0.2, FieldSpec.Holder.biasFor(NETHER).get("energy"), 1.0e-9);
        assertTrue(FieldSpec.Holder.biasFor(NETHER).get("energy")
                > FieldSpec.Holder.biasFor(OVERWORLD).getOrDefault("energy", 0.0));
    }

    private static FieldSpec load(String name) {
        try (InputStream stream = FieldSpecEffectTest.class
                .getResourceAsStream("/data/elesora/binding/field/" + name + ".json")) {
            assertTrue(stream != null, name + " field must ship");
            return FieldSpec.decode(JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))).result().orElseThrow();
        } catch (Exception error) {
            throw new RuntimeException(error);
        }
    }
}
