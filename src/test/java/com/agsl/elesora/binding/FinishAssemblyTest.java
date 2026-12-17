package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class FinishAssemblyTest {
    @Test
    void actualPartsSurviveStorageWithoutLosingVariantsOrStructure() {
        var base = ResourceLocation.parse("elesora:test_base");
        var finish = ResourceLocation.parse("elesora:test_finish");
        var a = new CompositionData("a", new SpeciesIdentity(List.of(new ElementCount(0, 1)), Optional.of(0L)));
        var b = new CompositionData("b", List.of(new ElementCount(0, 1, 2)));
        var slots = List.of(base, finish);
        var parts = FinishAssembly.match(slots, Map.of(finish, b, base, a)).orElseThrow();
        assertEquals(List.of(new ElementCount(0, 1), new ElementCount(0, 1, 2)), parts.counts());
        var json = FinishAssembly.CODEC.encodeStart(JsonOps.INSTANCE, parts).getOrThrow();
        assertEquals(parts, FinishAssembly.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        assertTrue(FinishAssembly.match(slots, Map.of(base, a)).isEmpty());
        assertTrue(FinishAssembly.match(List.of(base, base), Map.of(base, a, finish, b)).isEmpty());
    }
}
