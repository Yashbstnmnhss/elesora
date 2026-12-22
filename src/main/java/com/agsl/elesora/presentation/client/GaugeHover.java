package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.device.GaugeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class GaugeHover {
    private static final int ICON = 16;
    private static final int PADDING = 5;
    private static final int GAP = 4;
    private static final long PIN_MILLIS = 3000L;

    private static BlockPos pinnedPos;
    private static long pinnedAt;

    private GaugeHover() {
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        event.getLevel();
        if (!event.getLevel().isClientSide()) {
            return;
        }
        BlockPos pos = event.getPos();
        if (event.getLevel().getBlockEntity(pos) instanceof GaugeBlockEntity) {
            pinnedPos = pos.immutable();
            pinnedAt = System.currentTimeMillis();
        }
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.options.hideGui) {
            return;
        }
        if (minecraft.screen != null || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        BlockPos pos = target(minecraft);
        if (pos == null || !(minecraft.level.getBlockEntity(pos) instanceof GaugeBlockEntity gauge)) {
            return;
        }
        boolean hovering = isGauge(minecraft, minecraft.hitResult);
        int alpha = hovering ? 255 : pinAlpha();
        if (alpha <= 0) {
            return;
        }
        draw(event.getGuiGraphics(), minecraft, gauge, alpha);
    }

    private static boolean isGauge(Minecraft minecraft, HitResult hit) {
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        assert minecraft.level != null;
        return minecraft.level.getBlockEntity(pos) instanceof GaugeBlockEntity;
    }

    private static BlockPos target(Minecraft minecraft) {
        if (minecraft.hitResult != null && minecraft.hitResult.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = ((BlockHitResult) minecraft.hitResult).getBlockPos();
            assert minecraft.level != null;
            if (minecraft.level.getBlockEntity(pos) instanceof GaugeBlockEntity) {
                return pos;
            }
        }
        if (pinnedPos != null && belowPinLifetime()) {
            assert minecraft.level != null;
            if (minecraft.level.getBlockEntity(pinnedPos) instanceof GaugeBlockEntity) {
                return pinnedPos;
            }
        }
        return null;
    }

    private static boolean belowPinLifetime() {
        return System.currentTimeMillis() - pinnedAt < PIN_MILLIS;
    }

    private static int pinAlpha() {
        if (pinnedPos == null || !belowPinLifetime()) {
            return 0;
        }
        long remaining = PIN_MILLIS - (System.currentTimeMillis() - pinnedAt);
        return (int) Math.min(255.0, 255.0 * remaining / 500.0);
    }

    private static void draw(GuiGraphics graphics, Minecraft minecraft, GaugeBlockEntity gauge, int alpha) {
        Component label = gauge.label();
        Component value = gauge.value();
        List<Component> details = gauge.details();
        int screenWidth = minecraft.getWindow().getGuiScaledWidth();
        int screenHeight = minecraft.getWindow().getGuiScaledHeight();
        int textWidth = Math.max(minecraft.font.width(label), minecraft.font.width(value));
        for (Component detail : details) {
            textWidth = Math.max(textWidth, minecraft.font.width(detail));
        }
        int maxTextWidth = Math.max(1, screenWidth - 8 - PADDING * 2 - ICON - GAP);
        textWidth = Math.min(textWidth, maxTextWidth);
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component detail : details) {
            lines.addAll(minecraft.font.split(detail, textWidth));
        }
        int maxDetails = Math.max(0, (screenHeight - 48 - PADDING * 2) / minecraft.font.lineHeight - 2);
        boolean truncated = lines.size() > maxDetails;
        if (truncated) {
            lines = new ArrayList<>(lines.subList(0, maxDetails));
            if (!lines.isEmpty()) {
                lines.set(lines.size() - 1, Component.literal("…").getVisualOrderText());
            }
        }
        int width = PADDING + ICON + GAP + textWidth + PADDING;
        int height = PADDING + Math.max(ICON, minecraft.font.lineHeight * (2 + lines.size()) + 2) + PADDING;
        int centerX = screenWidth / 2;
        int centerY = screenHeight / 2;
        int x = centerX + 14;
        if (x + width > screenWidth - 4) {
            x = centerX - 14 - width;
        }
        x = Math.max(4, Math.min(x, screenWidth - width - 4));
        int y = centerY - height / 2;
        y = Math.max(4, Math.min(y, screenHeight - height - 40));

        int accent = "pressure".equals(gauge.icon()) ? 0xFF6FB7E8 : 0xFFE88A63;
        int background = withAlpha(0x14181D, (int) (alpha * 0.82));
        int border = withAlpha(0x0A0C0E, alpha);
        int top = withAlpha(accent & 0xFFFFFF, alpha);
        graphics.fill(x, y, x + width, y + height, background);
        graphics.fill(x, y, x + width, y + 1, top);
        graphics.fill(x, y + height - 1, x + width, y + height, border);
        graphics.fill(x, y, x + 1, y + height, border);
        graphics.fill(x + width - 1, y, x + width, y + height, border);

        ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Elesora.MODID,
                "textures/gui/property/" + gauge.icon() + ".png");
        graphics.blit(texture, x + PADDING, y + PADDING, 0, 0, ICON, ICON, ICON, ICON);

        int textX = x + PADDING + ICON + GAP;
        graphics.drawString(minecraft.font, minecraft.font.plainSubstrByWidth(label.getString(), textWidth),
                textX, y + PADDING, withAlpha(0xFFFFFF, alpha), false);
        graphics.drawString(minecraft.font, minecraft.font.plainSubstrByWidth(value.getString(), textWidth), textX,
                y + PADDING + minecraft.font.lineHeight + 2,
                withAlpha(accent & 0xFFFFFF, alpha), false);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(minecraft.font, lines.get(i), textX,
                    y + PADDING + minecraft.font.lineHeight * (2 + i) + 2,
                    withAlpha(0xC5CED4, alpha), false);
        }
    }

    private static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }
}
