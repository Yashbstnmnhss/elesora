package com.agsl.elesora.presentation.text;

import java.util.ArrayList;
import java.util.List;

public final class NumeralPatterns {
    private static final int GRID = GlyphPattern.GRID;
    private static final int SIDE = 4;
    private static final int CELL = GRID / SIDE;
    private static final int STROKE = CELL - 2;
    private static final int HALF = 4;
    private static final int FULL = HALF * 2;

    private NumeralPatterns() {
    }

    public static GlyphPattern of(int number) {
        int remaining = Math.max(0, number);
        List<GlyphStroke> strokes = new ArrayList<>();
        int total = SIDE * SIDE;
        for (int index = 0; index < total; index++) {
            int row = index / SIDE;
            int column = index % SIDE;
            int x = column * CELL;
            int y = row * CELL;
            if (remaining >= FULL) {
                strokes.add(new GlyphStroke(GlyphStrokeType.HOLLOW, x + 1, y + 1, STROKE, STROKE));
                remaining -= FULL;
            } else if (remaining >= HALF) {
                strokes.add(new GlyphStroke(GlyphStrokeType.SOLID, x + 1, y + 1, STROKE, STROKE));
                remaining -= HALF;
            } else if (remaining > 0) {
                strokes.add(new GlyphStroke(GlyphStrokeType.VERTICAL, x + 1, y + 1, STROKE - 1, STROKE));
                remaining--;
            } else {
                strokes.add(new GlyphStroke(GlyphStrokeType.HORIZONTAL, x + 1, y + 2, STROKE, STROKE - 2));
            }
        }
        return new GlyphPattern(List.copyOf(strokes));
    }

    public static GlyphPattern get(int number) {
        return of(number);
    }
}
