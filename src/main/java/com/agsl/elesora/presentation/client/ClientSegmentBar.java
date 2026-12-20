package com.agsl.elesora.presentation.client;

import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.presentation.text.LayerStack;
import com.agsl.elesora.presentation.text.PartsBar;
import com.agsl.elesora.presentation.text.SegmentBar;
import com.agsl.elesora.presentation.text.SegmentLegend;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

import java.util.List;

public final class ClientSegmentBar implements ClientTooltipComponent {
    private static final int MAX_WIDTH = 132;
    private static final int BAR_HEIGHT = 6;
    private static final int ROW_HEIGHT = 10;
    private static final int LAYER_WIDTH = 8;
    private static final int LAYER_GAP = 5;
    private final SegmentBar bar;
    private final List<SegmentBar.Segment> segments;
    private Font cachedFont;
    private int cachedWidth = -1;
    private SegmentLegend.Layout cachedLayout;

    public ClientSegmentBar(SegmentBar bar) {
        this.bar = bar;
        this.segments = List.copyOf(bar.segments());
    }

    @Override
    public int getHeight() {
        Font font = Minecraft.getInstance().font;
        int rows = layout(font).rows();
        if (stackedLayers()) {
            return Math.max(14, rows * ROW_HEIGHT) + 2;
        }
        return (bar instanceof PartsBar ? 0 : BAR_HEIGHT + 3) + rows * ROW_HEIGHT;
    }

    @Override
    public int getWidth(Font font) {
        return width();
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        int width = width();
        boolean parts = bar instanceof PartsBar;
        boolean stacked = stackedLayers();
        if (stacked) {
            int height = Math.max(14, layout(font).rows() * ROW_HEIGHT);
            graphics.fill(x, y, x + LAYER_WIDTH, y + height, 0xFF29252D);
            for (var band : LayerStack.bands(segments, height)) {
                int color = band.known() ? band.color() & 0xFFFFFF : 0x5C5C5C;
                graphics.fill(x, y + band.top(), x + LAYER_WIDTH, y + band.bottom(), 0xFF000000 | color);
            }
            graphics.renderOutline(x - 1, y - 1, LAYER_WIDTH + 2, height + 2, 0xFF17141A);
        } else if (!parts) {
            graphics.fill(x, y, x + width, y + BAR_HEIGHT, 0xFF29252D);
            double accumulated = 0.0;
            int left = x;
            for (var segment : segments) {
                double fraction = Double.isFinite(segment.fraction()) ? Math.max(0.0, segment.fraction()) : 0.0;
                accumulated += fraction;
                int right = x + (int) Math.round(Math.min(1.0, accumulated) * width);
                if (right <= left) {
                    continue;
                }
                int color = segment.known() ? segment.color() & 0xFFFFFF : 0x5C5C5C;
                graphics.fill(left, y, right, y + BAR_HEIGHT, 0xFF000000 | color);
                if (bar instanceof LiquidLayerChips) {
                    graphics.fill(left, y + BAR_HEIGHT - 1, right, y + BAR_HEIGHT, 0x55000000);
                }
                if (right < x + width) {
                    graphics.fill(right, y, right + 1, y + BAR_HEIGHT, 0xFF211E24);
                }
                left = right;
            }
            graphics.renderOutline(x - 1, y - 1, width + 2, BAR_HEIGHT + 2, 0xFF17141A);
        }
        int legendY = y + (parts || stacked ? 0 : BAR_HEIGHT + 3);
        int legendX = x + (stacked ? LAYER_WIDTH + LAYER_GAP : 0);
        for (var item : layout(font).items()) {
            int itemX = legendX + item.x();
            int itemY = legendY + item.row() * ROW_HEIGHT;
            if (item.marker()) {
                int color = item.known() ? item.color() & 0xFFFFFF : 0x5C5C5C;
                graphics.fill(itemX, itemY + 2, itemX + 4, itemY + 6, 0xFF000000 | color);
                itemX += item.text().isEmpty() ? 0 : 7;
            }
            if (!item.text().isEmpty()) {
                graphics.drawString(font, item.text(), itemX, itemY,
                        item.known() ? 0xFFC9C5C5 : 0xFF969199, false);
            }
        }
    }

    private SegmentLegend.Layout layout(Font font) {
        int currentWidth = width();
        if (cachedLayout != null && cachedFont == font && cachedWidth == currentWidth) {
            return cachedLayout;
        }
        boolean stacked = stackedLayers();
        cachedFont = font;
        cachedWidth = currentWidth;
        cachedLayout = SegmentLegend.arrange(stacked ? segments.reversed() : segments, !(bar instanceof PartsBar),
                currentWidth - (stacked ? LAYER_WIDTH + LAYER_GAP : 0), font::width);
        return cachedLayout;
    }

    private boolean stackedLayers() {
        return bar instanceof LiquidLayerChips && width() >= 28;
    }

    private static int width() {
        return Math.max(1, Math.min(MAX_WIDTH, Minecraft.getInstance().getWindow().getGuiScaledWidth() - 16));
    }
}
