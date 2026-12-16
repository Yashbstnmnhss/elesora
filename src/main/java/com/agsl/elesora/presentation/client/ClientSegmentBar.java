package com.agsl.elesora.presentation.client;

import com.agsl.elesora.presentation.text.PartNames;
import com.agsl.elesora.presentation.text.SegmentBar;
import com.agsl.elesora.presentation.text.SegmentLabels;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

import java.util.List;

public final class ClientSegmentBar implements ClientTooltipComponent {
    private static final int WIDTH = 132;
    private static final int BAR = 11;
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
            graphics.fill(left, y, right, y + 1, 0x40000000);
            String shown = inBarLabel(font, segment, right - left);
            if (!shown.isEmpty()) {
                int textX = left + (right - left - font.width(shown)) / 2;
                graphics.drawString(font, shown, textX, y + (BAR - 8) / 2,
                        SegmentLabels.contrastText(color), false);
            }
            if (right < x + WIDTH) {
                graphics.fill(right, y, Math.min(right + 1, x + WIDTH), y + BAR, 0xFF101010);
            }
            left = right;
        }
        if (needsBelowLabel()) {
            int count = segments.size();
            int slot = WIDTH / Math.max(1, count);
            for (int index = 0; index < count; index++) {
                SegmentBar.Segment segment = segments.get(index);
                String shown = SegmentLabels.legend(symbol(segment), percent(segment));
                if (shown.isEmpty()) {
                    continue;
                }
                graphics.drawString(font, shown, x + index * slot + 1, y + BAR + 2,
                        segment.known() ? 0xFFC8C8C8 : 0xFF909090, false);
            }
        }
        graphics.renderOutline(x - 1, y - 1, WIDTH + 2, BAR + 2, 0xFF000000);
    }

    private static String inBarLabel(Font font, SegmentBar.Segment segment, int room) {
        return SegmentLabels.inBar(symbol(segment), percent(segment), room, font::width);
    }

    private static String symbol(SegmentBar.Segment segment) {
        return PartNames.label(segment.label());
    }

    private static String percent(SegmentBar.Segment segment) {
        return segment.known() ? SegmentLabels.percent(segment.fraction()) : "";
    }

    private boolean needsBelowLabel() {
        return SegmentLabels.needsLegend(bar.segments(), WIDTH);
    }
}
