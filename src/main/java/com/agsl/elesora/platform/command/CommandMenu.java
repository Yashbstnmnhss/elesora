package com.agsl.elesora.platform.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.Map;
import java.util.TreeMap;

public final class CommandMenu {
    private CommandMenu() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                LiteralArgumentBuilder<CommandSourceStack> builder,
                                Map<String, String> aliases) {
        String name = builder.getLiteral();
        builder.executes(context -> show(dispatcher, context.getSource(), name));
        builder.then(Commands.literal("help")
                .executes(context -> show(dispatcher, context.getSource(), name)));
        var root = dispatcher.register(builder);
        for (var entry : new TreeMap<>(aliases).entrySet()) {
            CommandNode<CommandSourceStack> target = root;
            for (String segment : entry.getValue().split(" ")) {
                target = target.getChild(segment);
                if (target == null) {
                    throw new IllegalArgumentException("Unknown command path " + entry.getValue());
                }
            }
            var alias = Commands.literal(entry.getKey()).requires(target.getRequirement());
            if (target.getCommand() != null) {
                alias.executes(target.getCommand());
            }
            root.addChild(alias.redirect(target).build());
        }
    }

    private static int show(CommandDispatcher<CommandSourceStack> dispatcher,
                            CommandSourceStack source, String name) {
        var root = dispatcher.getRoot().getChild(name);
        int count = 0;
        for (var node : root.getChildren()) {
            if (node.getRedirect() != null || !node.canUse(source) || node.getChildren().isEmpty()) {
                continue;
            }
            var usages = dispatcher.getSmartUsage(node, source).values();
            String line = "/" + name + " " + node.getName() + "  " + String.join(" | ", usages);
            source.sendSuccess(() -> Component.literal(line), false);
            count++;
        }
        return count;
    }
}
