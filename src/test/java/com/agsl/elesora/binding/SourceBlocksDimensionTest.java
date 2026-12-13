package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class SourceBlocksDimensionTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");
    private static final ResourceLocation NETHER = ResourceLocation.parse("minecraft:the_nether");
    private static final ResourceLocation LOG = ResourceLocation.parse("minecraft:oak_log");

    @BeforeEach
    void setup() {
        FieldSpec.Holder.set(List.of(
                new FieldSpec(ResourceLocation.parse("elesora:t_over"), OVERWORLD,
                        java.util.Map.of(), java.util.Map.of("tag:logs", 1.0), null),
                new FieldSpec(ResourceLocation.parse("elesora:t_nether"), NETHER,
                        java.util.Map.of(), java.util.Map.of("tag:logs", 2.0), null)));
        SourceBlocks.putYield(LOG, 2.0);
    }

    @Test
    void netherWeighsMoreThanOverworld() {
        double overworld = SourceBlocks.yieldOf(LOG, OVERWORLD, List.of(), List.of("logs"));
        double nether = SourceBlocks.yieldOf(LOG, NETHER, List.of(), List.of("logs"));
        assertEquals(2.0, overworld, 1.0e-9);
        assertEquals(4.0, nether, 1.0e-9);
        assertTrue(nether > overworld);
    }

    @Test
    void sameDimensionIsDeterministic() {
        assertEquals(SourceBlocks.yieldOf(LOG, NETHER, List.of(), List.of("logs")),
                SourceBlocks.yieldOf(LOG, NETHER, List.of(), List.of("logs")), 1.0e-9);
    }

    @Test
    void unknownDimensionKeepsBaseWeight() {
        assertEquals(2.0, SourceBlocks.yieldOf(LOG,
                ResourceLocation.parse("minecraft:the_end"), List.of(), List.of("logs")), 1.0e-9);
    }
}
