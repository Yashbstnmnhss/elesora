package com.agsl.elesora.presentation.text;

import org.junit.jupiter.api.Test;

import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
    void belowLabelOnlyAppearsWhenTheBarLabelIsLost() {
        assertEquals("", SegmentLabels.below("Ab", "67%", 60, SIX));
        assertEquals("Ab", SegmentLabels.below("Ab", "67%", 30, SIX));
        assertEquals("2 species 50%", SegmentLabels.below("2 species", "50%", 80, SIX));
    }

    @Test
    void unknownSymbolStaysASingleQuestionMark() {
        assertEquals("? 33%", SegmentLabels.inBar("?", "33%", 60, SIX));
        assertEquals("?", SegmentLabels.inBar("?", "33%", 20, SIX));
    }
}
