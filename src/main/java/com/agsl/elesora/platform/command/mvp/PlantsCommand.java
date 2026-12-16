package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.conversion.ConversionHolder;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.binding.growth.PlantRelations;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class PlantsCommand {
    private static final PlantRelations.CompositionSource SOURCE =
            selector -> CompositionStore.get(selector.location());

    private PlantsCommand() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("crops")
                .executes(context -> {
                    ItemStack stack = MvpTargets.held(context.getSource());
                    send(context.getSource(), report(MvpTargets.itemId(stack)));
                    return 1;
                })
                .then(Commands.literal("at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> {
                                    BlockPos pos = BlockPosArgument.getBlockPos(context, "pos");
                                    send(context.getSource(),
                                            report(MvpTargets.blockIdAt(context.getSource(), pos)));
                                    return 1;
                                })))
                .then(Commands.literal("list")
                        .executes(context -> {
                            send(context.getSource(), list());
                            return 1;
                        })));
    }

    public static String report(ResourceLocation id) {
        List<ConversionSpec> matches = new ArrayList<>();
        for (ConversionSpec spec : ConversionHolder.all()) {
            if (spec.growth().present() && (touches(id, spec.from()) || touches(id, spec.to()))) {
                matches.add(spec);
            }
        }
        if (matches.isEmpty()) {
            return "crops " + id + " no growth/compost relation";
        }
        StringBuilder text = new StringBuilder();
        for (ConversionSpec spec : matches) {
            PlantRelations.GrowthResult growth = PlantRelations.evaluateGrowth(spec, SOURCE);
            PlantRelations.CompostResult compost = PlantRelations.evaluateCompost(spec, SOURCE);
            text.append("crops ").append(id)
                    .append(" conversion=").append(spec.id())
                    .append(" kind=").append(spec.kind())
                    .append(" method=").append(spec.method())
                    .append(" growth[supported=").append(growth.supported())
                    .append(" conserved=").append(growth.conserved())
                    .append(" unchanged=").append(growth.compositionUnchanged())
                    .append(" catalystConsumed=").append(growth.catalystConsumed())
                    .append(" missing=").append(growth.missing()).append(']')
                    .append(" compost[supported=").append(compost.supported())
                    .append(" conserved=").append(compost.conserved())
                    .append(" mineral=").append(compost.mineralPresent())
                    .append(" ratio=").append(compost.ratioOk())
                    .append(" missing=").append(compost.missing()).append(']')
                    .append('\n');
        }
        return text.toString().trim();
    }

    public static String list() {
        StringBuilder text = new StringBuilder("crops growth conversions=");
        int count = 0;
        for (ConversionSpec spec : ConversionHolder.all()) {
            if (!spec.growth().present()) {
                continue;
            }
            count++;
            text.append('\n').append(spec.id()).append(' ').append(spec.kind())
                    .append(" from=").append(display(spec.from()))
                    .append(" to=").append(display(spec.to()))
                    .append(" layers=").append(spec.growth().layers())
                    .append(" catalyst=").append(spec.growth().catalyst());
        }
        return text.append('\n').append("total=").append(count).toString();
    }

    private static boolean touches(ResourceLocation id, List<ConversionSpec.Selector> selectors) {
        for (ConversionSpec.Selector selector : selectors) {
            if (selector.location().equals(id)) {
                return true;
            }
            if (selector.tag() && MvpTargets.matchesTag(id, selector.location())) {
                return true;
            }
        }
        return false;
    }

    private static String display(List<ConversionSpec.Selector> selectors) {
        List<String> parts = new ArrayList<>();
        for (ConversionSpec.Selector selector : selectors) {
            parts.add(selector.display());
        }
        return String.join(",", parts);
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
