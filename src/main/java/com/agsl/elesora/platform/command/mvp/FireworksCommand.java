package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.binding.firework.FireworkSnapshot;
import com.agsl.elesora.platform.firework.FireworkServer;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

public final class FireworksCommand {
    private FireworksCommand() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("fireworks")
                .executes(context -> {
                    ItemStack stack = MvpTargets.held(context.getSource());
                    ResourceLocation id = MvpTargets.itemId(stack);
                    Map<ResourceLocation, FireworkSnapshot> snapshots = FireworkServer.snapshot().snapshots();
                    if (snapshots.isEmpty()) {
                        send(context.getSource(), "fireworks no snapshots");
                        return 1;
                    }
                    send(context.getSource(), report(id, snapshots));
                    return 1;
                }));
    }

    public static String report(ResourceLocation id, Map<ResourceLocation, FireworkSnapshot> snapshots) {
        FireworkSnapshot snapshot = snapshots.get(id);
        if (snapshot == null) {
            return "fireworks " + id + " no snapshot";
        }
        FireworkSnapshot.Params params = snapshot.params();
        StringBuilder text = new StringBuilder("fireworks ").append(id)
                .append(" shape=").append(snapshot.shape())
                .append(" symmetry=").append(round(params.symmetry()))
                .append(" energy=").append(round(params.energy()))
                .append(" cohesion=").append(round(params.cohesion()))
                .append(" colors=").append(params.colors())
                .append(" seed=").append(snapshot.seed())
                .append(" rays=").append(snapshot.rays())
                .append(" layers=").append(snapshot.layers())
                .append(" flight=").append(snapshot.flight())
                .append(" trail=").append(snapshot.trail())
                .append(" twinkle=").append(snapshot.twinkle())
                .append(" tint=").append(snapshot.tint());
        return text.toString();
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
