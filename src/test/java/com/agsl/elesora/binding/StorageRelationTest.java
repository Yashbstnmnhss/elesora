package com.agsl.elesora.binding;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageRelationTest {
    private static final String BLOCK = "minecraft:netherite_block";
    private static final String INGOT = "minecraft:netherite_ingot";

    @Test
    void storageEdgeIsOneWayBlockToIngots() throws IOException {
        StorageSpec spec = StorageSpec.decode(EquipmentData.json("binding/storage/netherite.json"))
                .getOrThrow();
        assertEquals(ResourceLocation.parse(BLOCK), spec.block());
        assertEquals(ResourceLocation.parse(INGOT), spec.ingot());
        assertEquals(9, spec.count());

        MassFactors.Edge edge = spec.edge();
        assertEquals(ResourceLocation.parse(BLOCK), edge.output());
        assertEquals(1, edge.outputCount());
        assertEquals(9, edge.inputs().size());
        assertTrue(edge.inputs().stream().allMatch(id -> id.equals(ResourceLocation.parse(INGOT))));
    }

    @Test
    void bundledStorageDataHasNoCycle() throws IOException {
        List<StorageSpec> specs = new ArrayList<>();
        for (var element : EquipmentData.all("binding/storage")) {
            specs.add(StorageSpec.decode(element).getOrThrow());
        }
        assertFalse(specs.isEmpty());
        assertFalse(StorageRelations.cyclic(specs));
        assertTrue(StorageRelations.validate(specs).isEmpty());
    }

    @Test
    void reversedRelationWouldFormACycleAndIsCaught() throws IOException {
        List<StorageSpec> specs = new ArrayList<>();
        for (var element : EquipmentData.all("binding/storage")) {
            specs.add(StorageSpec.decode(element).getOrThrow());
        }
        specs.add(StorageSpec.decode(JsonParser.parseString("""
                {"block":"minecraft:netherite_ingot","ingot":"minecraft:netherite_block","count":9}
                """)).getOrThrow());
        assertTrue(StorageRelations.cyclic(specs));
        assertTrue(StorageRelations.validate(specs).stream()
                .anyMatch(error -> error.contains("cycle")));
    }

    @Test
    void decodeRejectsNonStorageCount() {
        assertTrue(StorageSpec.decode(JsonParser.parseString("""
                {"block":"a:block","ingot":"a:ingot","count":1}
                """)).error().isPresent());
    }

    @Test
    void storageMassFactorIsNineTimesIngot() throws IOException {
        StorageSpec spec = StorageSpec.decode(EquipmentData.json("binding/storage/netherite.json"))
                .getOrThrow();
        Map<ResourceLocation, Double> factors = StorageRelations.factors(List.of(spec),
                Map.of(ResourceLocation.parse(INGOT), 1.0));
        assertEquals(9.0, factors.get(ResourceLocation.parse(BLOCK)), 1e-9);
    }
}
