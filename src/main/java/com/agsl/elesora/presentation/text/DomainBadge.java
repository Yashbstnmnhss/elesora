package com.agsl.elesora.presentation.text;

import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

public record DomainBadge(Kind kind, Component text, ItemStack icon) implements TooltipComponent {
    public DomainBadge(Kind kind, Component text) {
        this(kind, text, ItemStack.EMPTY);
    }

    public DomainBadge {
        icon = icon.copy();
    }
    public enum Kind {
        FOOD, POTION, FIREWORK, MATERIAL
    }
}
