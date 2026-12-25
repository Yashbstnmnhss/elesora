package com.agsl.elesora.binding.domain;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ColorRulesTest {
    @AfterEach
    void reset() {
        ColorRules.set(Map.of());
    }

    @Test
    void matchesLongestTokenFirst() {
        ColorRules.set(Map.of(
                "white", "#E9ECEC",
                "blue", "#35399D",
                "light_blue", "#3AAFD9"));

        assertEquals(0x3AAFD9, ColorRules.colorOf(ResourceLocation.parse("minecraft:light_blue_wool")));
        assertEquals(0x35399D, ColorRules.colorOf(ResourceLocation.parse("minecraft:blue_wool")));
        assertEquals(0xE9ECEC, ColorRules.colorOf(ResourceLocation.parse("minecraft:white_stained_glass")));
    }

    @Test
    void storedRgbOverridesLegacyNamedPaletteAndSupportsArbitraryColors() {
        var id = ResourceLocation.parse("elesora:arbitrary_color_sample");
        var previous = CompositionStore.allIdentities();
        try {
            ColorRules.set(Map.of("arbitrary", "#FFFFFF"));
            var color = new TraitValue.Vector(List.of(17.2, 103.6, 201.0));
            var species = new SpeciesIdentity(List.of(new ElementCount(0, 1)), Optional.empty());
            CompositionStore.putIdentity(id, new BindingIdentity(species,
                    new TraitSet(Map.of(ResourceLocation.parse("elesora:color"), color))));
            assertEquals(0x1168C9, ColorRules.colorOf(id));
            assertEquals(color, CompositionStore.identityOf(id).orElseThrow().traits().values()
                    .get(ResourceLocation.parse("elesora:color")));
        } finally {
            CompositionStore.clear();
            previous.forEach(CompositionStore::putIdentity);
        }
    }

    @Test
    void ignoresNonColorPrefixes() {
        ColorRules.set(Map.of("red", "#A12722"));

        assertEquals(-1, ColorRules.colorOf(ResourceLocation.parse("minecraft:redstone")));
        assertEquals(-1, ColorRules.colorOf(ResourceLocation.parse("minecraft:redstone_ore")));
        assertEquals(0xA12722, ColorRules.colorOf(ResourceLocation.parse("minecraft:red_wool")));
    }
}
