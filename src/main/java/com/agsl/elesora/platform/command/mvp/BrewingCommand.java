package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.PotionBinding;
import com.agsl.elesora.binding.PotionSpec;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.Map;

public final class BrewingCommand {
    private BrewingCommand() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("brewing")
                .executes(context -> {
                    ItemStack stack = MvpTargets.held(context.getSource());
                    ResourceLocation id = potionId(stack);
                    if (id == null) {
                        send(context.getSource(), "brewing held item has no potion");
                        return 1;
                    }
                    send(context.getSource(), report(id));
                    return 1;
                }));
    }

    public static String report(ResourceLocation id) {
        PotionSpec spec = PotionBinding.Holder.get(id);
        if (spec == null) {
            return "brewing " + id + " no potion binding";
        }
        PotionBinding.Composite composite = PotionBinding.composite(spec);
        Bundle content = composite.content();
        StringBuilder text = new StringBuilder("brewing ").append(id)
                .append(" container=").append(composite.container())
                .append(" concentration=").append(round(PotionBinding.concentration(spec)))
                .append(" parts=[");
        for (Map.Entry<String, Double> entry : content.fractions().entrySet()) {
            text.append(entry.getKey()).append('=').append(round(entry.getValue())).append(' ');
        }
        return text.append("] effects=").append(PotionBinding.predictedEffects(spec)).toString();
    }

    private static ResourceLocation potionId(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null || contents.potion().isEmpty()) {
            return null;
        }
        Potion potion = contents.potion().get().value();
        return BuiltInRegistries.POTION.getKey(potion);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
