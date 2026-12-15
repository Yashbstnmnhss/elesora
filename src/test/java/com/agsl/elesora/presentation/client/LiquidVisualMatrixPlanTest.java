package com.agsl.elesora.presentation.client;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidVisualMatrixPlanTest {
    private static final List<String> EXPECTED_FILES = List.of(
            "vis_a_settled_top.png",
            "vis_a_settled_oblique.png",
            "vis_a_break_oblique.png",
            "vis_a_flow_oblique.png",
            "vis_b_settled_oblique.png",
            "vis_b_settled_inside.png",
            "vis_b_natural_oblique.png",
            "vis_c_settled_side.png",
            "vis_c_settled_grazing.png",
            "vis_d_settled_oblique.png",
            "vis_e_settled_top.png",
            "vis_e_settled_oblique.png",
            "vis_e_break_oblique.png"
    );

    @Test
    void captureListIsDeterministicAndUnique() {
        assertEquals(EXPECTED_FILES, LiquidVisualMatrixPlan.files());
        assertEquals(EXPECTED_FILES, LiquidVisualMatrixPlan.files());
        Set<String> unique = new HashSet<>(LiquidVisualMatrixPlan.files());
        assertEquals(EXPECTED_FILES.size(), unique.size());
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
                "vis_a_settled_top.png", "a", "settled", "top",
                1.5, 64.0, -3.25, 90.0F, 0.0F, 1234L, 77L,
                List.of(new LiquidVisualMatrixPlan.CellView(1, 64, -3,
                        "minecraft:content_display", 1.0, 300.0,
                        List.of(new LiquidVisualMatrixPlan.Species("H\"2O", 1.0)),
                        List.of(new LiquidVisualMatrixPlan.Layer("9a6699", 0.5)))));
        String first = LiquidVisualMatrixPlan.manifest("world \"one\"", 42L, 7L, List.of(entry));
        String second = LiquidVisualMatrixPlan.manifest("world \"one\"", 42L, 7L, List.of(entry));
        assertEquals(first, second);
        assertTrue(first.contains("\"file\": \"vis_a_settled_top.png\""));
        assertTrue(first.contains("\"player\": {\"x\": 1.5, \"y\": 64, \"z\": -3.25, "
                + "\"xRot\": 90, \"yRot\": 0}"));
        assertTrue(first.contains("\"formula\": \"H\\\"2O\""));
        assertTrue(first.contains("\"tint\": \"9a6699\""));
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
