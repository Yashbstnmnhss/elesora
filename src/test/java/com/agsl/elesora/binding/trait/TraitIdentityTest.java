package com.agsl.elesora.binding.trait;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TraitIdentityTest {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("elesora", path);
    }

    private static TraitSet example() {
        return new TraitSet(Map.of(
                id("color"), new TraitValue.Vector(List.of(0.125, 0.5, 0.875)),
                id("state"), new TraitValue.Scalar(0.25),
                id("species"), new TraitValue.Symbol(id("oak"))));
    }

    @Test
    void identityRoundTripsThroughJsonAndNbt() {
        var identity = new BindingIdentity(new SpeciesIdentity(
                List.of(new ElementCount(3, 0, 2), new ElementCount(7, 1, 1)),
                Optional.of(17L)), example());
        var json = BindingIdentity.CODEC.encodeStart(JsonOps.INSTANCE, identity).getOrThrow();
        assertEquals(identity, BindingIdentity.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        var nbt = BindingIdentity.CODEC.encodeStart(NbtOps.INSTANCE, identity).getOrThrow();
        assertEquals(identity, BindingIdentity.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow());
        assertInstanceOf(CompoundTag.class, nbt);
        ((CompoundTag) nbt).remove("traits");
        assertTrue(BindingIdentity.CODEC.parse(NbtOps.INSTANCE, nbt).error().isPresent());
    }

    @Test
    void invalidTraitValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new TraitValue.Scalar(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new TraitValue.Vector(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new TraitValue.Vector(List.of(Double.POSITIVE_INFINITY)));
        assertTrue(TraitValue.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"type\":\"unrecognized\",\"value\":0}")).error().isPresent());
        assertTrue(TraitValue.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"type\":\"vector\",\"value\":[]}")).error().isPresent());
        assertEquals(new TraitValue.Scalar(0.0), new TraitValue.Scalar(-0.0));
    }

    @Test
    void valuesAreImmutableAndIdentityKeyIsDeterministic() {
        var vector = new ArrayList<>(List.of(0.2, 0.4, 0.6));
        var source = new LinkedHashMap<ResourceLocation, TraitValue>();
        source.put(id("species"), new TraitValue.Symbol(id("oak")));
        source.put(id("color"), new TraitValue.Vector(vector));
        var traits = new TraitSet(source);
        var equivalent = new TraitSet(Map.of(id("color"),
                new TraitValue.Vector(List.of(0.2, 0.4, 0.6)),
                id("species"), new TraitValue.Symbol(id("oak"))));
        vector.set(0, 0.9);
        source.clear();
        assertEquals(equivalent, traits);
        assertEquals(equivalent.key(), traits.key());
        assertThrows(UnsupportedOperationException.class,
                () -> traits.values().put(id("state"), new TraitValue.Scalar(1)));
        assertThrows(UnsupportedOperationException.class,
                () -> ((TraitValue.Vector) traits.values().get(id("color"))).values().add(0.0));

        var species = new SpeciesIdentity(List.of(new ElementCount(3, 2)), Optional.empty());
        var original = new BindingIdentity(species, traits);
        var different = new BindingIdentity(species, TraitSet.EMPTY);
        assertTrue(original.sameSpecies(different));
        assertNotEquals(original, different);
        assertNotEquals(original.key(), different.key());
    }

    @Test
    void compatibleMergePreservesBothDimensionsAndRejectsConflicts() {
        var wood = id("wood");
        var amount = id("amount");
        var oak = new TraitSet(Map.of(wood, new TraitValue.Symbol(id("oak"))));
        var birch = new TraitSet(Map.of(wood, new TraitValue.Symbol(id("birch"))));
        var scalar = new TraitSet(Map.of(amount, new TraitValue.Scalar(2.0)));
        assertEquals(oak, oak.mergeCompatible(oak).orElseThrow());
        assertEquals(oak, oak.mergeCompatible(TraitSet.EMPTY).orElseThrow());
        assertTrue(oak.mergeCompatible(birch).isEmpty());
        var merged = oak.mergeCompatible(scalar).orElseThrow();
        assertEquals(2, merged.values().size());
        assertEquals(merged, scalar.mergeCompatible(oak).orElseThrow());
        assertEquals(1, oak.values().size());
    }
}
