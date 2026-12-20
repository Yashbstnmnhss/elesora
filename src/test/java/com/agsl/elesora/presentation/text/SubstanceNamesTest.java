package com.agsl.elesora.presentation.text;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SubstanceNamesTest {
    @Test
    void keyFollowsItemId() {
        assertEquals("elesora.substance.minecraft.oak_stairs",
                SubstanceNames.key(ResourceLocation.parse("minecraft:oak_stairs")));
        assertEquals("elesora.substance.elesora.iron.dust",
                SubstanceNames.key(ResourceLocation.parse("elesora:iron/dust")));
    }

    @Test
    void missingKeyFallsBack() {
        assertFalse(SubstanceNames.has(ResourceLocation.parse("elesora:not_a_real_item")));
        assertEquals("Fe2O3", SubstanceNames.get(
                ResourceLocation.parse("elesora:not_a_real_item"), "Fe2O3"));
    }

    @Test
    void unknownRoleKeepsItsName() {
        assertEquals("custom", PartNames.label("custom"));
        assertEquals("custom ingot", PartNames.label("custom_ingot"));
        assertEquals("custom Fe2", PartNames.line("custom Fe2"));
    }
}
