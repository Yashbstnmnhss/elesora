package com.agsl.elesora.presentation.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

public final class ClientDetailsHint implements ClientTooltipComponent {
    private static final Component LABEL = Component.translatable("elesora.tooltip.details");

    @Override
    public int getHeight() {
        return 10;
    }

    @Override
    public int getWidth(Font font) {
        return font.width(LABEL) + 2;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        graphics.drawString(font, LABEL, x, y + 1, 0xFF7FA8C9, false);
    }
}
