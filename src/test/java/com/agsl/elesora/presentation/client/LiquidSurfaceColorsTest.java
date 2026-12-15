package com.agsl.elesora.presentation.client;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidSurfaceColorsTest {
    @Test
    void singleLayerShowsAMeniscusBrighterThanTheSurface() {
        int tint = 0x336699;

        List<Integer> rims = LiquidSurfaceColors.rims(new int[]{tint}, 0);

        assertEquals(List.of(LiquidSurfaceColors.meniscus(tint)), rims);
        assertTrue(LiquidSurfaceColors.luminance(rims.getFirst())
                > LiquidSurfaceColors.luminance(tint));
    }

    @Test
    void stackedLayersShowTheTintBelowEachInterface() {
        int bottom = 0x224466;
        int middle = 0xAA3322;
        int top = 0x33AA55;

        List<Integer> two = LiquidSurfaceColors.rims(new int[]{bottom, top}, 1);
        List<Integer> three = LiquidSurfaceColors.rims(new int[]{bottom, middle, top}, 2);

        assertEquals(List.of(LiquidSurfaceColors.interfaceTint(top, bottom)), two);
        assertEquals(List.of(LiquidSurfaceColors.interfaceTint(top, middle),
                LiquidSurfaceColors.interfaceTint(middle, bottom)), three);
    }

    @Test
    void interfaceStaysContrastingWhenTheTintsHaveSimilarLuminance() {
        int upper = 0x808080;
        int lower = 0x7A7A7A;

        int rim = LiquidSurfaceColors.interfaceTint(upper, lower);

        assertTrue(Math.abs(LiquidSurfaceColors.luminance(upper)
                - LiquidSurfaceColors.luminance(rim)) >= 48.0);
        assertTrue(Math.abs(LiquidSurfaceColors.luminance(lower)
                - LiquidSurfaceColors.luminance(rim)) >= 48.0);
    }

    @Test
    void interfaceKeepsTheLowerTintWhenItAlreadyContrasts() {
        assertEquals(0x6622AA, LiquidSurfaceColors.interfaceTint(0xDDDDDD, 0x6622AA));
    }

    @Test
    void rimCountIsCapped() {
        int[] tints = {0x111111, 0x222222, 0x333333, 0x444444, 0x555555, 0x666666};

        assertEquals(LiquidSurfaceColors.MAX_RIMS,
                LiquidSurfaceColors.rims(tints, tints.length - 1).size());
    }

    @Test
    void invalidInputHasNoRims() {
        assertTrue(LiquidSurfaceColors.rims(new int[0], 0).isEmpty());
        assertTrue(LiquidSurfaceColors.rims(new int[]{0x112233}, 3).isEmpty());
    }
}
