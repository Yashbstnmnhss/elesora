package com.agsl.elesora.presentation.client;

import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidFieldRendererSourceTest {
    @Test
    void quadsAreEmittedOnceWithOffsetSurface() throws Exception {
        String text = source();
        assertFalse(text.contains("-nx, -ny, -nz"),
                "quads must not emit a mirrored coplanar back face");
        int emits = text.split("emit\\(consumer, pose,", -1).length - 1;
        assertTrue(emits == 1, "expected one vertex emission path per quad, saw " + emits);
        assertTrue(text.contains("SURFACE_OFFSET"),
                "liquid surface must be lifted off block faces");
        assertTrue(text.contains("double offset = Math.min(SURFACE_OFFSET, height * 0.25);"),
                "thin layers must not get a full-height surface offset");
        assertTrue(text.contains("double top = Math.min(ceiling + FILM, bottom + height + offset);"),
                "box top must be lifted above the carrier face to be visible from above");
        assertTrue(text.contains("double fill = Math.max(0.0, Math.min(1.0, cell.volume() / capacity));"),
                "rendered height must follow the cell volume over its capacity");
        assertTrue(text.contains("double from = consumed / cellVolume * fill;"),
                "free layers must use the same fill fraction as contained layers");
        assertTrue(text.contains("double to = (consumed + layer.height()) / cellVolume * fill;"),
                "free layer tops must scale with the fill fraction");
        assertFalse(text.contains("double from = consumed / cellVolume;"),
                "free layers must not fill the whole shape regardless of volume");
    }

    @Test
    void stackedLayersGetAnInterfaceRimAndShadedSides() throws Exception {
        String text = source();
        assertTrue(text.contains("List<Integer> rims = uppermost ? rims(layers, index, cellVolume)"),
                "the upper layer of a free stack must derive interface rims");
        assertTrue(text.contains("List<Integer> rims = uppermost ? rims(stacked, index, cellVolume)"),
                "the upper layer of a contained stack must derive interface rims");
        String uv = Files.readString(Path.of(
                "src/main/java/com/agsl/elesora/presentation/client/FluidTextureUv.java"),
                StandardCharsets.UTF_8);
        assertTrue(uv.contains("block/water_still"),
                "water cells must use the vanilla water sprite");
        assertTrue(text.contains("LiquidVolume.renderSurfaceHeight(displayVolume)"),
                "water height must use the smoothed continuous surface contract");
        assertTrue(text.contains("double display = LiquidFieldState.displayVolume(pos, cell.volume());"),
                "neighbor clipping must use the smoothed display volume");
        assertTrue(text.contains("LiquidFieldState.displayVolume(pos, cell.volume())"),
                "render heights must interpolate payload volumes smoothly");
        assertTrue(text.contains("double ceiling = cell.water() ? WATER_SURFACE : 1.0;"),
                "full water cells must not rise above the vanilla water surface");
        assertTrue(text.contains("private static void surface("),
                "the surface must be drawn with its interface rings");
        assertTrue(text.contains("private static List<Integer> rims("),
                "interface rims must be derived from the layers below");
        assertTrue(text.contains("float sideRed = red * SIDE_SHADE;"),
                "side quads must be shaded so a thin layer reads as a volume");
    }

    private static String source() throws Exception {
        Path source = Path.of(
                "src/main/java/com/agsl/elesora/presentation/client/LiquidFieldRenderer.java");
        Assumptions.assumeTrue(Files.isRegularFile(source),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        return Files.readString(source, StandardCharsets.UTF_8);
    }

    @Test
    void onlySameLiquidCellsShareAndSmoothSurfaces() {
        LiquidFieldPayload.Cell waterA = cell(true, false, 0x336699);
        LiquidFieldPayload.Cell waterB = cell(true, false, 0x996633);
        LiquidFieldPayload.Cell lavaA = cell(false, true, 0x889b56);
        LiquidFieldPayload.Cell lavaB = cell(false, true, 0x112233);
        LiquidFieldPayload.Cell milkA = cell(false, false, 0xffffff);
        LiquidFieldPayload.Cell milkB = cell(false, false, 0xffffff);
        LiquidFieldPayload.Cell serum = cell(false, false, 0x8393ae);
        assertTrue(LiquidFieldRenderer.sameLiquid(waterA, waterB));
        assertTrue(LiquidFieldRenderer.sameLiquid(lavaA, lavaB));
        assertTrue(LiquidFieldRenderer.sameLiquid(milkA, milkB));
        assertFalse(LiquidFieldRenderer.sameLiquid(milkA, serum));
        assertFalse(LiquidFieldRenderer.sameLiquid(waterA, lavaA));
        assertFalse(LiquidFieldRenderer.sameLiquid(lavaA, milkA));
    }

    private static LiquidFieldPayload.Cell cell(boolean water, boolean hot, int tint) {
        return new LiquidFieldPayload.Cell(0, 64, 0, 0.5F, tint,
                List.of(new LiquidFieldPayload.Layer(0.5F, tint)), water, hot);
    }
}
