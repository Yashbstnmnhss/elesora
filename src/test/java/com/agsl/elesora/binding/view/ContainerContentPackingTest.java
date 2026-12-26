package com.agsl.elesora.binding.view;

import com.agsl.elesora.substance.compound.ElementCount;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ContainerContentPackingTest {
    private static final Path ROOT = Path.of("src/main/resources/data/elesora/binding");

    @Test
    void additiveCountsAndPackingAreExplicitDatapackFacts() throws Exception {
        var ordinary = view("potion");
        var splash = view("splash_potion");
        var lingering = view("lingering_potion");
        assertTrue(ordinary.additives().isEmpty());
        var tipped = view("tipped_arrow");
        assertEquals(8, tipped.portions());
        assertEquals(id("minecraft:arrow"), tipped.shell());
        assertEquals(List.of(id("minecraft:gunpowder")), splash.additives());
        assertEquals(List.of(id("minecraft:gunpowder"), id("minecraft:dragon_breath")), lingering.additives());
        assertEquals(Set.of(id("minecraft:dragon_breath")), lingering.contentOnlyAdditives());
        var honey = ContainerContentSpec.decode(JsonParser.parseString(Files.readString(
                ROOT.resolve("container_content/honey.json")))).getOrThrow();
        assertEquals(new ContainerContentSpec.Packing(id("minecraft:honey_bottle"), id("minecraft:honey_block"), 4), honey.packing());
        assertFalse(honey.profile().isEmpty());
    }

    @Test
    void shellSubtractionPreservesFullAbsoluteCountsAndRejectsMissingSupport() {
        var shell = List.of(new ElementCount(0, 2), new ElementCount(1, 2));
        var content = List.of(new ElementCount(0, 2), new ElementCount(1, 2));
        var combined = ContainerContentSpec.combine(shell, content);
        assertEquals(List.of(new ElementCount(0, 4), new ElementCount(1, 4)), combined);
        assertEquals(content, ContainerContentSpec.subtract(combined, shell).orElseThrow());
        assertTrue(ContainerContentSpec.subtract(shell, combined).isEmpty());
        var batch = ContainerContentSpec.combinePortioned(shell, content, 8);
        assertEquals(List.of(new ElementCount(0, 18), new ElementCount(1, 18)), batch);
        assertEquals(content, ContainerContentSpec.subtract(batch, ContainerContentSpec.scale(shell, 8)).orElseThrow());
    }

    @Test
    void snowSpeciesReferenceAndEntityContentsAreDeclaredWithoutIndependentProfiles() throws Exception {
        var snow = ContainerContentSpec.decode(JsonParser.parseString(Files.readString(
                ROOT.resolve("container_content/powder_snow.json")))).getOrThrow();
        assertEquals(id("elesora:content/water"), snow.speciesReference());
        assertTrue(snow.profile().isEmpty());
        assertEquals(com.agsl.elesora.thermo.Phase.SOLID, snow.phase());
        assertEquals(com.agsl.elesora.binding.StructureKind.GRANULAR, snow.contentStructure());
        assertTrue(snow.phaseMembers().contains(id("minecraft:blue_ice")));
        var entityView = view("entity_bucket");
        assertEquals(Set.of(id("minecraft:water_bucket")), entityView.contentOnlyAdditives());
        for (var name : List.of("cod","salmon","pufferfish","tropical_fish","axolotl","tadpole")) {
            var body = ContainerContentSpec.decode(JsonParser.parseString(Files.readString(
                    ROOT.resolve("container_content/" + name + "_bucket.json")))).getOrThrow();
            assertEquals(id("minecraft:" + name), body.bodySpecies());
            assertNull(body.sourceItem());
            assertTrue(body.profile().isEmpty());
        }
    }

    private static ContainerViewSpec view(String name) throws Exception {
        return ContainerViewSpec.decode(JsonParser.parseString(Files.readString(ROOT.resolve("container_view/" + name + ".json")))).getOrThrow();
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }
}
