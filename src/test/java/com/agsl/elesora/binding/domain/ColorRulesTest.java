package com.agsl.elesora.binding.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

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
    void ignoresNonColorPrefixes() {
        ColorRules.set(Map.of("red", "#A12722"));

        assertEquals(-1, ColorRules.colorOf(ResourceLocation.parse("minecraft:redstone")));
        assertEquals(-1, ColorRules.colorOf(ResourceLocation.parse("minecraft:redstone_ore")));
        assertEquals(0xA12722, ColorRules.colorOf(ResourceLocation.parse("minecraft:red_wool")));
    }
}
