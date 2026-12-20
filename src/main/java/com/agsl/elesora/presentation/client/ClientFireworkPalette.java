package com.agsl.elesora.presentation.client;

import com.agsl.elesora.presentation.text.FireworkPalette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

import java.util.List;

public final class ClientFireworkPalette implements ClientTooltipComponent {
    private final FireworkPalette palette;

    public ClientFireworkPalette(FireworkPalette palette) {
        this.palette = palette;
    }

    @Override
    public int getHeight() {
        return 12;
    }

    @Override
    public int getWidth(Font font) {
        return Math.max(1, Math.min(132, Minecraft.getInstance().getWindow().getGuiScaledWidth() - 16));
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        String number = palette.index() + ".";
        graphics.drawString(font, number, x, y, 0xFFAAA5AA, false);
        int left = x + font.width(number) + 4;
        int right = x + getWidth(font);
        int available = Math.max(0, right - left);
        if (!palette.fades().isEmpty()) {
            int split = left + Math.max(0, (available - 12) / 2);
            drawColors(graphics, font, palette.colors(), palette.colorCount(), left, split, y);
            graphics.drawString(font, "›", split + 2, y, 0xFFAAA5AA, false);
            drawColors(graphics, font, palette.fades(), palette.fadeCount(), split + 12, right, y);
        } else {
            drawColors(graphics, font, palette.colors(), palette.colorCount(), left, right, y);
        }
    }

    private static void drawColors(GuiGraphics graphics, Font font, List<Integer> colors, int total,
                                   int left, int right, int y) {
        int available = Math.max(0, right - left);
        int shown = Math.min(colors.size(), available / 7);
        while (shown > 0 && shown < total
                && shown * 7 + font.width("+" + (total - shown)) > available) {
            shown--;
        }
        for (int index = 0; index < shown; index++) {
            int start = left + index * 7;
            graphics.fill(start, y + 2, start + 5, y + 7, 0xFF000000 | colors.get(index) & 0xFFFFFF);
        }
        if (shown < total) {
            String more = "+" + (total - shown);
            if (font.width(more) <= available - shown * 7) {
                graphics.drawString(font, more, left + shown * 7, y, 0xFFAAA5AA, false);
            }
        }
    }
}
