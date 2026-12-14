package com.agsl.elesora.presentation.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class DetailsSelection {
    private static ItemStack stack = ItemStack.EMPTY;
    private static Bounds hint;
    private static boolean suppressHint;

    private DetailsSelection() {
    }

    public static void remember(ItemStack value) {
        stack = value == null || value.isEmpty() ? ItemStack.EMPTY : value.copy();
    }

    public static void hint(Bounds bounds) {
        hint = bounds;
    }

    public static void clearHint() {
        hint = null;
    }

    public static boolean click(int x, int y) {
        if (hint == null || !hint.contains(x, y) || stack.isEmpty()) {
            return false;
        }
        hint = null;
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new SubstanceDetailsScreen(stack));
        return true;
    }

    public static Bounds bounds() {
        return hint;
    }

    public static boolean suppressHint() {
        return suppressHint;
    }

    public static void suppressHint(boolean value) {
        suppressHint = value;
    }

    public static ItemStack stack() {
        return stack;
    }

    public record Bounds(int x, int y, int width, int height) {
        public boolean contains(int px, int py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }
}
