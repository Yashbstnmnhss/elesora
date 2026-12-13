package com.agsl.elesora.binding.domain;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AssetIndexTest {
    @AfterEach
    void reset() {
        AssetIndex.set(Map.of());
    }

    @Test
    void resolvesItemTextureHash() {
        AssetIndex.set(Map.of("elesora/textures/item/sample.png", "0123456789abcdef"));
        assertEquals("0123456789abcdef",
                AssetIndex.itemTexture(ResourceLocation.parse("elesora:sample")));
        assertNull(AssetIndex.itemTexture(ResourceLocation.parse("elesora:missing")));
    }

    @Test
    void resolvesSoundHash() {
        AssetIndex.set(Map.of("elesora/sounds/records/sample.ogg", "abcdef"));
        assertEquals("abcdef", AssetIndex.sound(ResourceLocation.parse("elesora:sample")));
    }
}
