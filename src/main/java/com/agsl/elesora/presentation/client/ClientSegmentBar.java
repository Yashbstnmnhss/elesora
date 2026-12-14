package com.agsl.elesora.presentation.client;

import com.agsl.elesora.presentation.text.PartNames;
import com.agsl.elesora.presentation.text.SegmentBar;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

import java.util.List;

public final class ClientSegmentBar implements ClientTooltipComponent {
    private static final int WIDTH = 132;
    private static final int BAR = 8;
    private static final int LABEL = 9;

    private final SegmentBar bar;

    public ClientSegmentBar(SegmentBar bar) {
        this.bar = bar;
    }

    @Override
    public int getHeight() {
        return BAR + 2 + (needsBelowLabel() ? LABEL : 0);
    }

    @Override
    public int getWidth(Font font) {
        return WIDTH;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        List<SegmentBar.Segment> segments = bar.segments();
        graphics.fill(x, y, x + WIDTH, y + BAR, 0xFF1B1B1B);
        double accumulated = 0.0;
        int left = x;
        for (SegmentBar.Segment segment : segments) {
            accumulated += Math.max(0.0, segment.fraction());
            int right = x + (int) Math.round(Math.min(1.0, accumulated) * WIDTH);
            if (right <= left) {
                continue;
            }
            int color = segment.known() ? segment.color() & 0xFFFFFF : 0x5C5C5C;
            graphics.fill(left, y, right, y + BAR, 0xFF000000 | color);
            String label = segment.label();
            String shown = PartNames.label(label);
            if (!shown.isEmpty() && shown.length() <= 3
                    && font.width(shown) <= right - left - 3) {
                int textX = left + (right - left - font.width(shown)) / 2;
                graphics.drawString(font, shown, textX, y + (BAR - 8) / 2,
                        bright(color) ? 0xFF202020 : 0xFFFFFFFF, false);
            }
            if (right < x + WIDTH) {
                graphics.fill(right, y, Math.min(right + 1, x + WIDTH), y + BAR, 0xFF101010);
            }
            left = right;
        }
        if (needsBelowLabel()) {
            int cursor = x;
            double fraction = 0.0;
            for (SegmentBar.Segment segment : segments) {
                int width = (int) Math.round(Math.max(0.0, segment.fraction()) * WIDTH);
                String label = segment.label();
                String shown = PartNames.label(label);
                if (shown.length() > 3 && font.width(shown) <= width - 2) {
                    graphics.drawString(font, shown, cursor + (width - font.width(shown)) / 2,
                            y + BAR + 2, 0xFFAAAAAA, false);
                }
                cursor += width;
                fraction += segment.fraction();
            }
            if (fraction <= 0.0 && cursor == x) {
                graphics.drawString(font, "?", x + 2, y + BAR + 2, 0xFFAAAAAA, false);
            }
        }
        graphics.renderOutline(x - 1, y - 1, WIDTH + 2, BAR + 2, 0xFF000000);
    }

    private boolean needsBelowLabel() {
        for (SegmentBar.Segment segment : bar.segments()) {
            if (segment.label().length() > 3) {
                return true;
            }
        }
        return false;
    }

    private static boolean bright(int rgb) {
        int red = rgb >> 16 & 0xFF;
        int green = rgb >> 8 & 0xFF;
        int blue = rgb & 0xFF;
        return red * 299 + green * 587 + blue * 114 > 140000;
    }
}
