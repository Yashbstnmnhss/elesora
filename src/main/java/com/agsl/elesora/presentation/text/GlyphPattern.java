package com.agsl.elesora.presentation.text;

import java.util.List;

public record GlyphPattern(List<GlyphStroke> strokes) {
    public static final int GRID = 16;
}
