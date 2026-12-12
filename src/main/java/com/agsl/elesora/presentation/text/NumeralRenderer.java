package com.agsl.elesora.presentation.text;

import net.minecraft.client.gui.GuiGraphics;

public final class NumeralRenderer {
    private NumeralRenderer() {
    }

    public static void render(GuiGraphics graphics, GlyphPattern pattern, int x, int y, int size, int color) {
        for (GlyphStroke stroke : pattern.strokes()) {
            int x0 = x + scale(stroke.x(), size);
            int y0 = y + scale(stroke.y(), size);
            int x1 = x + scale(stroke.x() + stroke.width(), size);
            int y1 = y + scale(stroke.y() + stroke.height(), size);
            switch (stroke.type()) {
                case HOLLOW -> {
                    int thickness = Math.max(1, size / 16);
                    graphics.fill(x0, y0, x1, y0 + thickness, color);
                    graphics.fill(x0, y1 - thickness, x1, y1, color);
                    graphics.fill(x0, y0, x0 + thickness, y1, color);
                    graphics.fill(x1 - thickness, y0, x1, y1, color);
                }
                case SOLID, HORIZONTAL, VERTICAL -> graphics.fill(x0, y0, x1, y1, color);
            }
        }
    }

    private static int scale(int value, int size) {
        return value * size / GlyphPattern.GRID;
    }
}
