package com.agsl.elesora.presentation.text;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SegmentLabelsTest {
    private static final ToIntFunction<String> SIX = text -> text.length() * 6;

    @Test
    void percentRoundsAndClampsTheAtomicFraction() {
        assertEquals("67%", SegmentLabels.percent(2.0 / 3.0));
        assertEquals("0%", SegmentLabels.percent(-1.0));
        assertEquals("100%", SegmentLabels.percent(2.0));
    }

    @Test
    void inBarKeepsSymbolAndPercentOnlyWhenItFits() {
        assertEquals("Ab 67%", SegmentLabels.inBar("Ab", "67%", 60, SIX));
        assertEquals("67%", SegmentLabels.inBar("Ab", "67%", 30, SIX));
        assertEquals("Ab", SegmentLabels.inBar("Ab", "67%", 20, SIX));
        assertEquals("", SegmentLabels.inBar("Ab", "67%", 8, SIX));
    }

    @Test
    void unknownSymbolStaysASingleQuestionMark() {
        assertEquals("? 33%", SegmentLabels.inBar("?", "33%", 60, SIX));
        assertEquals("?", SegmentLabels.inBar("?", "33%", 20, SIX));
    }

    @Test
    void legendAlwaysShowsTheAtomicFraction() {
        assertEquals("Ab 67%", SegmentLabels.legend("Ab", "67%"));
        assertEquals("67%", SegmentLabels.legend("", "67%"));
        assertEquals("Ab", SegmentLabels.legend("Ab", ""));
        assertEquals("?", SegmentLabels.legend("?", ""));
    }

    @Test
    void narrowKnownSegmentsRequestALegend() {
        List<SegmentBar.Segment> wide = List.of(
                new SegmentBar.Segment(0x112233, 0.5, "Ab", true),
                new SegmentBar.Segment(0x445566, 0.5, "Cd", true));
        List<SegmentBar.Segment> narrow = List.of(
                new SegmentBar.Segment(0x112233, 0.2, "Ab", true),
                new SegmentBar.Segment(0x445566, 0.8, "Cd", true));
        assertFalse(SegmentLabels.needsLegend(wide, 132));
        assertTrue(SegmentLabels.needsLegend(narrow, 132));
        assertFalse(SegmentLabels.needsLegend(List.of(
                new SegmentBar.Segment(0x5C5C5C, 1.0, "?", false)), 132));
    }

    @Test
    void legendTextKeepsContrastOnLightAndDarkSegments() {
        assertEquals(0xFF101010, SegmentLabels.contrastText(0x66B0AF));
        assertEquals(0xFFFFFFFF, SegmentLabels.contrastText(0x9D5357));
    }
}
