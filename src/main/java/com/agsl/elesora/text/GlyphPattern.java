package com.agsl.elesora.text;

import java.util.List;

public record GlyphPattern(List<GlyphStroke> strokes) {
    public static final int GRID = 16;
}
