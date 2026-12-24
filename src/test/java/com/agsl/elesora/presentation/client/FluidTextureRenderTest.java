package com.agsl.elesora.presentation.client;

import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidTextureRenderTest {
    @Test
    void hotSpritesUseVanillaLavaAndCoolSpritesUseWater() {
        assertEquals("minecraft:block/lava_still", FluidTextureUv.top(true).toString());
        assertEquals("minecraft:block/lava_flow", FluidTextureUv.side(true).toString());
        assertEquals("minecraft:block/water_still", FluidTextureUv.top(false).toString());
        assertEquals("minecraft:block/water_flow", FluidTextureUv.side(false).toString());
        assertNotEquals(FluidTextureUv.top(true), FluidTextureUv.side(true));
        assertNotEquals(FluidTextureUv.top(false), FluidTextureUv.side(false));
    }

    @Test
    void hotColorKeepsLavaTextureColorsWhileCoolKeepsTint() {
        assertEquals(0xFFFFFF, FluidTextureUv.color(true, 0x123456));
        assertEquals(0x123456, FluidTextureUv.color(false, 0x123456));
    }

    @Test
    void topAndSideFacesUseSeparateAxisMapping() {
        double[] top = FluidTextureUv.map(0.1F, 0.3F, 0.2F, 0.4F,
                0.0F, 1.0F, 0.0F, 0.5, 0.9, 0.25);
        assertEquals(0.2, top[0], 1.0e-6);
        assertEquals(0.25, top[1], 1.0e-6);
        double[] east = FluidTextureUv.map(0.1F, 0.3F, 0.2F, 0.4F,
                1.0F, 0.0F, 0.0F, 0.2, 0.5, 0.75);
        assertEquals(0.175, east[0], 1.0e-6);
        assertEquals(0.25, east[1], 1.0e-6);
        double[] south = FluidTextureUv.map(0.1F, 0.3F, 0.2F, 0.4F,
                0.0F, 0.0F, 1.0F, 0.75, 0.5, 0.9);
        assertArrayEquals(east, south, 1.0e-6);
        assertTrue(FluidTextureUv.verticalFace(0.0F));
        assertFalse(FluidTextureUv.verticalFace(1.0F));
        assertFalse(FluidTextureUv.verticalFace(-1.0F));
    }

    @Test
    void sideUvClampsToSpriteFrame() {
        double[] low = FluidTextureUv.map(0.1F, 0.3F, 0.2F, 0.4F,
                0.0F, 0.0F, 1.0F, -2.0, -1.0, 0.5);
        assertEquals(0.1, low[0], 1.0e-6);
        assertEquals(0.3, low[1], 1.0e-6);
        double[] high = FluidTextureUv.map(0.1F, 0.3F, 0.2F, 0.4F,
                0.0F, 0.0F, 1.0F, 2.0, 3.0, 0.5);
        assertEquals(0.2, high[0], 1.0e-6);
        assertEquals(0.2, high[1], 1.0e-6);
    }

    @Test
    void sideUsesHalfSpriteSpanLikeVanillaFlowTextures() {
        double[] bottomLow = FluidTextureUv.map(0.0F, 1.0F, 0.0F, 1.0F,
                1.0F, 0.0F, 0.0F, 1.0, 0.0, 0.0);
        double[] topHigh = FluidTextureUv.map(0.0F, 1.0F, 0.0F, 1.0F,
                1.0F, 0.0F, 0.0F, 1.0, 1.0, 1.0);
        assertEquals(0.5, topHigh[0] - bottomLow[0], 1.0e-6);
        assertEquals(-0.5, topHigh[1] - bottomLow[1], 1.0e-6);
        double[] top = FluidTextureUv.map(0.0F, 1.0F, 0.0F, 1.0F,
                0.0F, 1.0F, 0.0F, 1.0, 0.0, 1.0);
        assertEquals(1.0, top[0], 1.0e-6);
        assertEquals(1.0, top[1], 1.0e-6);
    }

    @Test
    void bundledFluidTexturesAreSquareAnimatedStrips() throws Exception {
        assertTexture("fluid_still_cool.png", 16);
        assertTexture("fluid_flow_cool.png", 32);
    }

    private static void assertTexture(String name, int frame) throws Exception {
        String path = "/assets/elesora/textures/block/" + name;
        try (InputStream stream = FluidTextureRenderTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            assertNotNull(FluidTextureRenderTest.class.getResourceAsStream(path + ".mcmeta"),
                    path + ".mcmeta");
            DataInputStream data = new DataInputStream(stream);
            byte[] signature = new byte[8];
            data.readFully(signature);
            assertEquals((byte) 0x89, signature[0]);
            data.readInt();
            byte[] type = new byte[4];
            data.readFully(type);
            assertEquals("IHDR", new String(type, java.nio.charset.StandardCharsets.US_ASCII));
            int width = data.readInt();
            int height = data.readInt();
            assertEquals(frame, width, name);
            assertEquals(0, height % width, name);
            assertTrue(height / width > 1, name);
        }
    }
}
