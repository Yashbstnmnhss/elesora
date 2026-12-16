package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.BiologyRulesHolder;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

public final class BiologyCommand {
    private BiologyCommand() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("biology")
                .executes(context -> {
                    ItemStack stack = MvpTargets.held(context.getSource());
                    ResourceLocation id = MvpTargets.itemId(stack);
                    send(context.getSource(), report(id, MvpTargets.itemTags(id), "",
                            MvpTargets.dimension(context.getSource()), 1.0));
                    return 1;
                })
                .then(Commands.literal("at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> {
                                    BlockPos pos = BlockPosArgument.getBlockPos(context, "pos");
                                    ResourceLocation id = MvpTargets.blockIdAt(context.getSource(), pos);
                                    send(context.getSource(), report(id, MvpTargets.itemTags(id), "",
                                            MvpTargets.dimension(context.getSource()), 1.0));
                                    return 1;
                                }))));
    }

    public static String report(ResourceLocation id, Set<String> tags, String category,
                                ResourceLocation dimension, double bulk) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return "biology " + id + " no element table";
        }
        BiologyRules rules = BiologyRulesHolder.get();
        Biomass.Composition composition = Biomass.of(table, id, tags, category, dimension, bulk, rules);
        if (!composition.resolved()) {
            return "biology " + id + " no organ match";
        }
        StringBuilder text = new StringBuilder("biology ").append(id)
                .append(" organ=").append(composition.organ())
                .append(" environment=").append(composition.environment())
                .append(" size=").append(composition.size())
                .append(" backbone=").append(composition.backbone())
                .append(" counts=[");
        for (ElementCount count : composition.counts()) {
            text.append(count.elementIndex()).append(':').append(count.count()).append(' ');
        }
        return text.append(']').toString();
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
