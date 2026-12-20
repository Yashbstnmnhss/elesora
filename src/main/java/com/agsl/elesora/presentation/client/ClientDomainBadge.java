package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.presentation.text.DomainBadge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public final class ClientDomainBadge implements ClientTooltipComponent {
    private static final int ICON = 16;
    private static final int TEXT_OFFSET = 20;
    private static final ResourceLocation FOOD = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "textures/gui/tooltip/food.png");
    private static final ResourceLocation POTION = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "textures/gui/tooltip/drink.png");
    private static final ResourceLocation FIREWORK = ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "textures/gui/tooltip/firework.png");
    private final DomainBadge badge;

    public ClientDomainBadge(DomainBadge badge) {
        this.badge = badge;
    }

    @Override
    public int getHeight() {
        return Math.max(badge.icon().isEmpty() ? 10 : ICON, lines(Minecraft.getInstance().font).size() * 10) + 2;
    }

    @Override
    public int getWidth(Font font) {
        return Math.min(Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledWidth() - 16),
                Math.min(164, TEXT_OFFSET + font.width(badge.text())));
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        if (!badge.icon().isEmpty()) {
            ResourceLocation texture = switch (badge.kind()) {
                case FOOD -> FOOD;
                case POTION -> POTION;
                case FIREWORK -> FIREWORK;
                case MATERIAL -> null;
            };
            if (texture != null) {
                graphics.blit(texture, x, y, 0, 0, ICON, ICON, ICON, ICON);
            }
        }
        List<String> lines = lines(font);
        int textY = y + (!badge.icon().isEmpty() && lines.size() == 1 ? (ICON - font.lineHeight) / 2 : 0);
        for (int index = 0; index < lines.size(); index++) {
            graphics.drawString(font, lines.get(index), x + TEXT_OFFSET, textY + index * 10, 0xFFC9C5C5, false);
        }
    }

    private List<String> lines(Font font) {
        int available = Math.max(0, getWidth(font) - TEXT_OFFSET);
        String remaining = badge.text().getString().strip();
        List<String> lines = new ArrayList<>(2);
        while (!remaining.isEmpty() && lines.size() < 2 && available > 0) {
            int end = 0;
            int wordBreak = -1;
            while (end < remaining.length()) {
                int next = remaining.offsetByCodePoints(end, 1);
                if (font.width(remaining.substring(0, next)) > available) {
                    break;
                }
                end = next;
                if (Character.isWhitespace(remaining.codePointBefore(end))) {
                    wordBreak = end;
                }
            }
            if (end == 0) {
                break;
            }
            if (end < remaining.length() && wordBreak > 0) {
                end = wordBreak;
            }
            String line = remaining.substring(0, end).strip();
            remaining = remaining.substring(end).strip();
            if (lines.size() == 1 && !remaining.isEmpty()) {
                while (!line.isEmpty() && font.width(line + "…") > available) {
                    line = line.substring(0, line.offsetByCodePoints(line.length(), -1));
                }
                line = font.width("…") <= available ? line + "…" : "";
            }
            lines.add(line);
        }
        return List.copyOf(lines);
    }
}
