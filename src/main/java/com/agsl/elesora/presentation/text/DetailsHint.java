package com.agsl.elesora.presentation.text;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

public record DetailsHint() implements TooltipComponent {
    public static final DetailsHint INSTANCE = new DetailsHint();
}
