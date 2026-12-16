package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.notation.NotationBinding;
import com.agsl.elesora.notation.NotationCanonical;
import com.agsl.elesora.notation.NotationCompiler;
import com.agsl.elesora.notation.NotationParser;
import com.agsl.elesora.notation.Token;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class NotationCommand {
    private NotationCommand() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("notation")
                .then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(context -> {
                            send(context.getSource(), report(StringArgumentType.getString(context, "text")));
                            return 1;
                        })));
    }

    public static String report(String text) {
        NotationParser.ParseResult parsed = NotationParser.parse(text);
        if (!parsed.ok()) {
            return "notation error=" + parsed.error().code();
        }
        List<Token> tokens = parsed.tokens();
        StringBuilder result = new StringBuilder("notation tokens=").append(tokens.size())
                .append(" canonical=").append(NotationCanonical.of(tokens));
        for (Token token : tokens) {
            result.append('\n').append(token.kind()).append('=')
                    .append(NotationCanonical.spanText(token));
        }
        JsonObject predicate = NotationCompiler.compile(tokens);
        result.append("\npredicate=").append(predicate);
        NotationBinding.Compilation binding = NotationBinding.compileOrError(tokens);
        if (!binding.ok()) {
            return result.append("\nbinding error=").append(binding.error().code()).toString();
        }
        result.append("\nbindings=").append(binding.groups().size());
        for (NotationBinding.Group group : binding.groups()) {
            result.append("\nmotif[").append(group.index()).append("]=").append(group.spec());
        }
        return result.toString();
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
