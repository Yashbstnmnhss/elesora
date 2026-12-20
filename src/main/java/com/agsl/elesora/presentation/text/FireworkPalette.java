package com.agsl.elesora.presentation.text;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.List;

public record FireworkPalette(int index, List<Integer> colors, List<Integer> fades,
                              int colorCount, int fadeCount) implements TooltipComponent {
    public FireworkPalette {
        colors = List.copyOf(colors);
        fades = List.copyOf(fades);
    }
}
