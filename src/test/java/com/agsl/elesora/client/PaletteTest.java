package com.agsl.elesora.presentation.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.util.GsonHelper;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.thermo.Phase;

class PaletteTest {
    static Palette shipped() throws Exception {
        try (InputStream stream = PaletteTest.class.getResourceAsStream("/assets/elesora/palette.json")) {
            assertNotNull(stream, "palette.json must ship with the mod");
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return Palette.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        }
    }

    @AfterEach
    void resetPalette() {
        PaletteHolder.set(Palette.DEFAULT);
    }

    @Test
    void shippedPaletteParses() throws Exception {
        Palette palette = shipped();
        assertEquals(4, palette.phaseColors().size());
        for (Phase phase : Phase.values()) {
            int color = palette.phaseColor(phase);
            assertEquals(0xFF, color >>> 24, phase + " must be opaque");
        }
    }

    @Test
    void phaseColorsComeFromOneSource() throws Exception {
        Palette palette = shipped();
        PaletteHolder.set(palette);
        for (Phase phase : Phase.values()) {
            assertEquals(palette.phaseColor(phase), PhasePalette.color(phase),
                    "PhasePalette must resolve " + phase + " from the loaded palette");
        }
    }

    @Test
    void elementColorUsesPaletteCoefficients() throws Exception {
        PaletteHolder.set(shipped());
        Element element = new Element(0, 1, 1, "E", "e", 2, 3.0, 4.0, 5.0, 6.0, List.of(), false);
        int color = ElementColor.of(element);
        assertEquals(0xFF, color >>> 24, "element color must be opaque");

        Palette changed = new Palette(shipped().phaseColors(),
                new Palette.ElementTint(0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 1.0, 0.0, 0.0),
                shipped().bond(), shipped().atom());
        PaletteHolder.set(changed);
        int saturated = ElementColor.of(element);
        assertTrue((saturated & 0xFFFFFF) != (color & 0xFFFFFF),
                "changing palette coefficients must change the color");
    }

    @Test
    void atomRadiusStaysInPaletteBounds() throws Exception {
        PaletteHolder.set(shipped());
        Palette palette = shipped();
        Element small = new Element(0, 1, 1, "E", "e", 0, 1.0, 0.0, 1.0, 1.0, List.of(), false);
        Element large = new Element(1, 1, 2, "F", "f", 4, 1.0, 10.0, 1.0, 1.0, List.of(), false);
        for (Element element : List.of(small, large)) {
            double radius = AtomRadius.of(element);
            assertTrue(radius >= palette.atom().min() && radius <= palette.atom().max(),
                    "radius out of palette bounds: " + radius);
        }
    }
}
