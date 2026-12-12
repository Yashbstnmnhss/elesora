package com.agsl.elesora.presentation.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NumeralPatternsTest {
    @Test
    void gridIsAlwaysFilled() {
        for (int number : new int[]{0, 1, 4, 8, 35, 128}) {
            GlyphPattern pattern = NumeralPatterns.of(number);
            assertEquals(16, pattern.strokes().size());
            for (GlyphStroke stroke : pattern.strokes()) {
                assertTrue(stroke.x() >= 0 && stroke.y() >= 0);
                assertTrue(stroke.x() + stroke.width() <= GlyphPattern.GRID);
                assertTrue(stroke.y() + stroke.height() <= GlyphPattern.GRID);
            }
        }
    }

    @Test
    void carriesFollowHalfAndFull() {
        assertEquals(GlyphStrokeType.VERTICAL, NumeralPatterns.of(1).strokes().getFirst().type());
        assertEquals(GlyphStrokeType.SOLID, NumeralPatterns.of(4).strokes().getFirst().type());
        assertEquals(GlyphStrokeType.HOLLOW, NumeralPatterns.of(8).strokes().getFirst().type());
        assertEquals(GlyphStrokeType.HORIZONTAL, NumeralPatterns.of(0).strokes().getFirst().type());
    }

    @Test
    void numberThirtyFiveUsesFourHollowAndThreeVerticals() {
        var strokes = NumeralPatterns.of(35).strokes();
        long hollow = strokes.stream().filter(s -> s.type() == GlyphStrokeType.HOLLOW).count();
        long vertical = strokes.stream().filter(s -> s.type() == GlyphStrokeType.VERTICAL).count();
        assertEquals(4, hollow);
        assertEquals(3, vertical);
    }
}
