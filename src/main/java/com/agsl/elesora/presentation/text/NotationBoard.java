package com.agsl.elesora.presentation.text;

import com.agsl.elesora.notation.Token;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.List;

public record NotationBoard(List<Token> tokens) implements TooltipComponent {
    public NotationBoard {
        tokens = List.copyOf(tokens);
    }

    public static NotationBoard of(List<Token> tokens) {
        return new NotationBoard(tokens);
    }
}
