package com.agsl.elesora.platform.command.mvp;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class MvpCommandEntries {
    private MvpCommandEntries() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("mvp");
        BiologyCommand.addTo(root);
        FoodCommand.addTo(root);
        BrewingCommand.addTo(root);
        FireworksCommand.addTo(root);
        EquipmentCommand.addTo(root);
        PlantsCommand.addTo(root);
        NotationCommand.addTo(root);
        return root;
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(command());
    }
}
