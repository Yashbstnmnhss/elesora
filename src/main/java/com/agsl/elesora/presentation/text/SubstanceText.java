package com.agsl.elesora.presentation.text;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.Locale;

public final class SubstanceText {
    private SubstanceText() {
    }

    public static Component formula(String fallback, List<ElementShare> shares, int color) {
        if (shares.isEmpty() || shares.stream().noneMatch(ElementShare::known)) {
            if (fallback.isEmpty()) {
                return unknown();
            }
            return Component.literal(fallback).withStyle(style -> style
                    .withColor(rgb(color))
                    .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, fallback)));
        }
        MutableComponent root = Component.empty();
        for (ElementShare share : shares) {
            if (!share.known()) {
                root.append(unknown());
                continue;
            }
            int elementColor = rgb(share.color());
            root.append(Component.literal(share.symbol()).withStyle(style -> style
                    .withColor(elementColor)
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, elementHover(share)))));
            if (share.count() > 1) {
                root.append(Component.literal(FormulaText.subscript(share.count()))
                        .withStyle(style -> style.withColor(elementColor)));
            }
        }
        return root.withStyle(style -> style.withClickEvent(new ClickEvent(
                ClickEvent.Action.COPY_TO_CLIPBOARD, plain(shares))));
    }

    public static boolean complete(List<ElementShare> shares) {
        return !shares.isEmpty() && shares.stream().allMatch(ElementShare::known);
    }

    public static String plain(List<ElementShare> shares) {
        StringBuilder builder = new StringBuilder();
        for (ElementShare share : shares) {
            if (!share.known()) {
                builder.append('?');
                continue;
            }
            builder.append(share.symbol());
            if (share.count() > 1) {
                builder.append(share.count());
            }
        }
        return builder.toString();
    }

    public static Component elementHover(ElementShare share) {
        if (!share.known()) {
            return unknown();
        }
        return Component.translatable("elesora.tooltip.element", share.symbol(), share.count(),
                String.valueOf(share.percent()));
    }

    public static Component labeled(String key, String value, int color) {
        return Component.translatable(key, value).withStyle(style -> style.withColor(rgb(color)));
    }

    public static Component labeled(String key, Component value, int color) {
        return Component.translatable(key, value).withStyle(style -> style.withColor(rgb(color)));
    }

    public static Component measured(String key, double value, int color) {
        if (!Double.isFinite(value) || value <= 0.0) {
            return Component.translatable(key, unknown())
                    .withStyle(style -> style.withColor(rgb(color)));
        }
        String shown = number(value);
        return Component.translatable(key, shown).withStyle(style -> style
                .withColor(rgb(color))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.literal(String.format(Locale.ROOT, "%.4f", value)))));
    }

    public static Component phase(Component label, int color) {
        return Component.translatable("elesora.tooltip.phase", label)
                .withStyle(style -> style.withColor(rgb(color)));
    }

    public static Component unknown() {
        return Component.literal("?").withStyle(ChatFormatting.DARK_GRAY);
    }

    public static String number(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static int rgb(int color) {
        return color & 0xFFFFFF;
    }
}
