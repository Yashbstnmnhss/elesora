package com.agsl.elesora.presentation.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

public final class ClientDetailsHint implements ClientTooltipComponent {
    private static final int WIDTH = 88;
    private static final int HEIGHT = 13;

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public int getWidth(Font font) {
        return WIDTH;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xFF2B2B2B);
        graphics.renderOutline(x, y, WIDTH, HEIGHT, 0xFF8A8A8A);
        Component label = Component.translatable("elesora.tooltip.details");
        graphics.drawString(font, label, x + (WIDTH - font.width(label)) / 2,
                y + (HEIGHT - 8) / 2, 0xFFE0E0E0, false);
    }
}
