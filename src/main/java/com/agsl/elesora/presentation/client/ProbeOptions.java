package com.agsl.elesora.presentation.client;

import net.minecraft.client.Minecraft;

final class ProbeOptions {
    private static Boolean previous;

    private ProbeOptions() {
    }

    static void quietTooltips(Minecraft minecraft) {
        if (previous == null) {
            previous = minecraft.options.advancedItemTooltips;
            minecraft.options.advancedItemTooltips = false;
        }
    }

    static void restore(Minecraft minecraft) {
        if (previous != null) {
            minecraft.options.advancedItemTooltips = previous;
            previous = null;
        }
    }
}
