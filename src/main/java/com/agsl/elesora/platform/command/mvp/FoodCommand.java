package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.binding.domain.food.FoodObservable;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

public final class FoodCommand {
    private FoodCommand() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("food")
                .executes(context -> {
                    ItemStack stack = MvpTargets.held(context.getSource());
                    send(context.getSource(), report(MvpTargets.itemId(stack), stack));
                    return 1;
                }));
    }

    public static String report(ResourceLocation id, ItemStack stack) {
        FoodObservable observable = FoodSystem.observable(id);
        var food = stack.get(DataComponents.FOOD);
        StringBuilder text = new StringBuilder("food ").append(id);
        if (observable != null) {
            text.append(" nutrition=").append(observable.nutrition())
                    .append(" saturation=").append(observable.saturation())
                    .append(" effects=[");
            for (FoodObservable.Effect effect : observable.effects()) {
                text.append(effect.effect()).append('@').append(effect.weight()).append(' ');
            }
            text.append("] returned=").append(observable.returnedContainer());
        }
        if (food != null) {
            if (observable == null) {
                text.append(" nutrition=").append(food.nutrition())
                        .append(" saturation=").append(food.saturation())
                        .append(" source=component");
            }
            text.append(" stack={nutrition=").append(food.nutrition())
                    .append(" saturation=").append(food.saturation())
                    .append(" eat_seconds=").append(food.eatSeconds())
                    .append(" can_always_eat=").append(food.canAlwaysEat())
                    .append(" effects=[");
            for (var effect : food.effects()) {
                MobEffectInstance instance = effect.effect();
                text.append(BuiltInRegistries.MOB_EFFECT.getKey(instance.getEffect().value()))
                        .append('@').append(effect.probability())
                        .append('/').append(instance.getDuration())
                        .append('/').append(instance.getAmplifier()).append(' ');
            }
            text.append("] remainder=")
                    .append(food.usingConvertsTo()
                            .map(item -> BuiltInRegistries.ITEM.getKey(item.getItem()).toString())
                            .orElse("none"))
                    .append('}');
        } else {
            if (observable == null) {
                text.append(" no observable");
            }
            text.append(" stack=none");
        }
        FoodSystem.Nutrients nutrients = FoodSystem.nutrients(stack);
        if (nutrients != null) {
            text.append(" derived h=").append(nutrients.hydrogen())
                    .append(" o=").append(nutrients.oxygen())
                    .append(" c=").append(nutrients.carbon())
                    .append(" n=").append(nutrients.protein());
        }
        return text.toString();
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
