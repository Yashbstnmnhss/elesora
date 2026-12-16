package com.agsl.elesora.presentation.client;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidVisualMatrixPlanTest {
    @Test
    void captureListIsDeterministicAndUnique() {
        List<LiquidVisualMatrixPlan.Capture> first = LiquidVisualMatrixPlan.captures();
        List<LiquidVisualMatrixPlan.Capture> second = LiquidVisualMatrixPlan.captures();
        assertEquals(first, second);
        assertEquals(LiquidVisualMatrixPlan.files(), LiquidVisualMatrixPlan.files());
        Set<String> unique = new HashSet<>(LiquidVisualMatrixPlan.files());
        assertEquals(first.size(), unique.size());
        assertTrue(first.size() <= LiquidVisualMatrixPlan.MAX_CAPTURES,
                "captures must stay within the bound: " + first.size());
        assertTrue(LiquidVisualMatrixPlan.bounded());
        assertEquals(377, first.size());
    }

    @Test
    void captureListCoversEveryAngleSampleAndCase() {
        List<LiquidVisualMatrixPlan.Capture> captures = LiquidVisualMatrixPlan.captures();
        for (LiquidVisualMatrixPlan.Angle angle : LiquidVisualMatrixPlan.Angle.values()) {
            assertTrue(captures.stream().anyMatch(capture -> capture.angle() == angle),
                    "missing angle " + angle.id());
        }
        for (LiquidVisualMatrixPlan.Sample sample : LiquidVisualMatrixPlan.Sample.values()) {
            assertTrue(captures.stream().anyMatch(capture -> capture.sample() == sample),
                    "missing sample " + sample.id());
        }
        for (LiquidVisualMatrixPlan.Case caseName : LiquidVisualMatrixPlan.Case.values()) {
            assertTrue(captures.stream().anyMatch(capture -> capture.caseName() == caseName),
                    "missing case " + caseName.id());
        }
    }

    @Test
    void boundedSequencesKeepOneAngleAndSixTicks() {
        List<LiquidVisualMatrixPlan.Capture> captures = LiquidVisualMatrixPlan.captures();
        int lastOffset = LiquidVisualMatrixPlan.bounded()
                ? LiquidVisualMatrixPlan.BOUNDED_BREAK_TICKS
                : LiquidVisualMatrixPlan.FULL_BREAK_TICKS;
        for (LiquidVisualMatrixPlan.Capture capture : captures) {
            if (!capture.sequence()) {
                continue;
            }
            assertEquals(LiquidVisualMatrixPlan.Angle.OBLIQUE, capture.angle());
            assertTrue(capture.tickOffset() >= 0 && capture.tickOffset() <= lastOffset);
        }
        int paired = 2 * (lastOffset + 1);
        for (LiquidVisualMatrixPlan.Sample sample : LiquidVisualMatrixPlan.EXTREMES) {
            assertEquals(paired, count(captures, sample,
                    LiquidVisualMatrixPlan.Case.BREAK));
        }
        for (LiquidVisualMatrixPlan.Sample sample : LiquidVisualMatrixPlan.EXTREME_SETTLED) {
            assertEquals(paired, count(captures, sample,
                    LiquidVisualMatrixPlan.Case.SETTLED));
        }
        for (LiquidVisualMatrixPlan.Sample sample : LiquidVisualMatrixPlan.LAYERED) {
            assertEquals(paired, count(captures, sample,
                    LiquidVisualMatrixPlan.Case.SETTLED));
        }
        for (LiquidVisualMatrixPlan.Sample sample : LiquidVisualMatrixPlan.EXTREME_PLACE) {
            assertEquals(paired, count(captures, sample,
                    LiquidVisualMatrixPlan.Case.PLACE));
        }
        for (LiquidVisualMatrixPlan.Sample sample : LiquidVisualMatrixPlan.EXTREMES) {
            assertEquals(lastOffset + 1, count(captures, sample,
                    LiquidVisualMatrixPlan.Case.BREAK, LiquidVisualMatrixPlan.Variant.VANILLA));
        }
    }

    @Test
    void controlCapturesPairEverySequenceWithVanillaWater() {
        List<LiquidVisualMatrixPlan.Capture> captures = LiquidVisualMatrixPlan.captures();
        for (LiquidVisualMatrixPlan.Capture capture : captures) {
            if (!capture.sequence()) {
                continue;
            }
            LiquidVisualMatrixPlan.Variant paired = capture.variant()
                    == LiquidVisualMatrixPlan.Variant.ELESORA
                    ? LiquidVisualMatrixPlan.Variant.VANILLA
                    : LiquidVisualMatrixPlan.Variant.ELESORA;
            assertTrue(captures.stream().anyMatch(other ->
                            other.sequence()
                                    && other.sample() == capture.sample()
                                    && other.caseName() == capture.caseName()
                                    && other.angle() == capture.angle()
                                    && other.variant() == paired
                                    && other.tickOffset() == capture.tickOffset()),
                    "unpaired capture " + capture.file());
            if (capture.variant() == LiquidVisualMatrixPlan.Variant.VANILLA) {
                assertTrue(capture.file().endsWith("_water.png"),
                        "control file must be marked: " + capture.file());
            }
        }
    }

    private static long count(List<LiquidVisualMatrixPlan.Capture> captures,
                              LiquidVisualMatrixPlan.Sample sample,
                              LiquidVisualMatrixPlan.Case caseName) {
        return captures.stream()
                .filter(capture -> capture.sample() == sample)
                .filter(capture -> capture.caseName() == caseName)
                .filter(LiquidVisualMatrixPlan.Capture::sequence)
                .count();
    }

    private static long count(List<LiquidVisualMatrixPlan.Capture> captures,
                              LiquidVisualMatrixPlan.Sample sample,
                              LiquidVisualMatrixPlan.Case caseName,
                              LiquidVisualMatrixPlan.Variant variant) {
        return captures.stream()
                .filter(capture -> capture.sample() == sample)
                .filter(capture -> capture.caseName() == caseName)
                .filter(capture -> capture.variant() == variant)
                .filter(LiquidVisualMatrixPlan.Capture::sequence)
                .count();
    }

    @Test
    void anglesKeepTheDocumentedRotations() {
        assertEquals(90.0F, LiquidVisualMatrixPlan.Angle.TOP.xRot());
        assertEquals(0.0F, LiquidVisualMatrixPlan.Angle.TOP.yRot());
        assertEquals(45.0F, LiquidVisualMatrixPlan.Angle.OBLIQUE.xRot());
        assertEquals(135.0F, LiquidVisualMatrixPlan.Angle.OBLIQUE.yRot());
        assertEquals(0.0F, LiquidVisualMatrixPlan.Angle.INSIDE.xRot());
        assertEquals(135.0F, LiquidVisualMatrixPlan.Angle.INSIDE.yRot());
        assertEquals(0.0F, LiquidVisualMatrixPlan.Angle.SIDE.xRot());
        assertEquals(0.0F, LiquidVisualMatrixPlan.Angle.SIDE.yRot());
        assertEquals(10.0F, LiquidVisualMatrixPlan.Angle.GRAZING.xRot());
        assertEquals(180.0F, LiquidVisualMatrixPlan.Angle.GRAZING.yRot());
    }

    @Test
    void manifestJsonIsDeterministicAndEscapesText() {
        LiquidVisualMatrixPlan.Entry entry = new LiquidVisualMatrixPlan.Entry(
                "vis_stairs_break_oblique_t1.png", "stairs", "break", "oblique", "elesora", 1,
                1.5, 64.0, -3.25, 45.0F, 135.0F, 1234L, 77L,
                "minecraft:oak_stairs[waterlogged=true]",
                "Block{elesora:substance}[level=7]",
                "content_field", "block_entity", "elesora:substance[amount=7]", 7,
                new LiquidVisualMatrixPlan.CellState("H\"2O", 1.0, 300.0),
                new LiquidVisualMatrixPlan.CellState("H\"2O", 0.5, 301.0),
                new LiquidVisualMatrixPlan.Delta(0.25, 0.5, 1),
                List.of(new LiquidVisualMatrixPlan.Assertion("conservation",
                        "no creation", "dVolume=0.25", false, false)),
                "volume jump",
                List.of(new LiquidVisualMatrixPlan.CellView(1, 64, -3,
                        "minecraft:content_display", 1.0, 300.0,
                        List.of(new LiquidVisualMatrixPlan.Species("H\"2O", 1.0)),
                        List.of(new LiquidVisualMatrixPlan.Layer("9a6699", 0.5, 1.0)))));
        LiquidVisualMatrixPlan.CaseSummary summary = new LiquidVisualMatrixPlan.CaseSummary(
                "stairs/break", 2, 1, 1, 0, 0.25, 0.5, 1,
                List.of(new LiquidVisualMatrixPlan.SeriesPoint(0, 1.0, 2.0, 1),
                        new LiquidVisualMatrixPlan.SeriesPoint(1, 1.25, 2.5, 2)));
        String first = LiquidVisualMatrixPlan.manifest("world \"one\"", 42L, 7L, 3, true,
                List.of(summary), List.of(entry));
        String second = LiquidVisualMatrixPlan.manifest("world \"one\"", 42L, 7L, 3, true,
                List.of(summary), List.of(entry));
        assertEquals(first, second);
        assertTrue(first.contains("\"file\": \"vis_stairs_break_oblique_t1.png\""));
        assertTrue(first.contains("\"tickOffset\": 1"));
        assertTrue(first.contains("\"bounded\": true"));
        assertTrue(first.contains("\"plannedCaptures\": 3"));
        assertTrue(first.contains("\"capturedEntries\": 1"));
        assertTrue(first.contains("\"player\": {\"x\": 1.5, \"y\": 64, \"z\": -3.25, "
                + "\"xRot\": 45, \"yRot\": 135}"));
        assertTrue(first.contains("\"blockBefore\": \"minecraft:oak_stairs[waterlogged=true]\""));
        assertTrue(first.contains("\"variant\": \"elesora\""));
        assertTrue(first.contains("\"blockAfter\": \"Block{elesora:substance}[level=7]\""));
        assertTrue(first.contains("\"fluidAfter\": \"elesora:substance[amount=7]\""));
        assertTrue(first.contains("\"fluidAmount\": 7"));
        assertTrue(first.contains("\"holderBefore\": \"content_field\""));
        assertTrue(first.contains("\"holderAfter\": \"block_entity\""));
        assertTrue(first.contains("\"cellBefore\": {\"formula\": \"H\\\"2O\", \"volume\": 1, "
                + "\"temperature\": 300}"));
        assertTrue(first.contains("\"cellAfter\": {\"formula\": \"H\\\"2O\", \"volume\": 0.5, "
                + "\"temperature\": 301}"));
        assertTrue(first.contains("\"delta\": {\"volume\": 0.25, \"moles\": 0.5, "
                + "\"layers\": 1}"));
        assertTrue(first.contains("\"anomaly\": \"volume jump\""));
        assertTrue(first.contains("\"name\": \"conservation\""));
        assertTrue(first.contains("\"case\": \"stairs/break\", \"ticks\": 2, \"passed\": 1, "
                + "\"failed\": 1"));
        assertTrue(first.contains("\"series\": [{\"t\": 0, \"volume\": 1, \"moles\": 2, "
                + "\"layers\": 1}"));
        assertTrue(first.contains("\"world\": \"world \\\"one\\\"\""));
        assertFalse(first.contains("NaN"));
        assertTrue(first.endsWith("}\n"));
    }

    @Test
    void numbersStayLocaleIndependentAndTrimmed() {
        assertEquals("0", LiquidVisualMatrixPlan.number(-0.0));
        assertEquals("2", LiquidVisualMatrixPlan.number(2.0));
        assertEquals("0.5", LiquidVisualMatrixPlan.number(0.5));
        assertEquals("-3.25", LiquidVisualMatrixPlan.number(-3.25));
        assertEquals("0.175058", LiquidVisualMatrixPlan.number(0.1750581));
    }
}
