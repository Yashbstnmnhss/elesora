package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.binding.firework.FireworkSnapshot;
import com.agsl.elesora.platform.firework.FireworkServer;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;

import java.util.List;
import java.util.Locale;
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
                        send(context.getSource(), "fireworks no snapshots " + stackText(stack));
                        return 1;
                    }
                    send(context.getSource(), report(id, snapshots, stack));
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

    public static String report(ResourceLocation id, Map<ResourceLocation, FireworkSnapshot> snapshots,
                                ItemStack stack) {
        return report(id, snapshots) + " " + stackText(stack);
    }

    private static String stackText(ItemStack stack) {
        Fireworks fireworks = stack.get(DataComponents.FIREWORKS);
        FireworkExplosion star = stack.get(DataComponents.FIREWORK_EXPLOSION);
        if (fireworks == null && star == null) {
            return "stack=none";
        }
        StringBuilder text = new StringBuilder("stack={");
        if (fireworks != null) {
            text.append("flight_duration=").append(fireworks.flightDuration()).append(" explosions=[");
            List<FireworkExplosion> explosions = fireworks.explosions();
            for (int index = 0; index < explosions.size(); index++) {
                if (index > 0) {
                    text.append(", ");
                }
                appendExplosion(text, explosions.get(index));
            }
            text.append(']');
        } else {
            appendExplosion(text, star);
        }
        return text.append('}').toString();
    }

    private static void appendExplosion(StringBuilder text, FireworkExplosion explosion) {
        text.append("{shape=").append(explosion.shape().getSerializedName())
                .append(" colors=");
        appendColors(text, explosion.colors());
        text.append(" fade=");
        appendColors(text, explosion.fadeColors());
        text.append(" trail=").append(explosion.hasTrail())
                .append(" twinkle=").append(explosion.hasTwinkle()).append('}');
    }

    private static void appendColors(StringBuilder text, IntList colors) {
        text.append('[');
        for (int index = 0; index < colors.size(); index++) {
            if (index > 0) {
                text.append(',');
            }
            text.append(String.format(Locale.ROOT, "#%06X", colors.getInt(index) & 0xFFFFFF));
        }
        text.append(']');
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
