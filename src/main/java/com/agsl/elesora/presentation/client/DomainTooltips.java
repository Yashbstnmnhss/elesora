package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.firework.FireworkSnapshot;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.presentation.text.DomainBadge;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DomainTooltips {
    private DomainTooltips() {
    }

    public static List<DomainBadge> of(ItemStack stack) {
        List<DomainBadge> badges = new ArrayList<>(2);
        var food = stack.get(DataComponents.FOOD);
        if (food != null) {
            badges.add(new DomainBadge(DomainBadge.Kind.FOOD,
                    Component.translatable("elesora.tooltip.domain.food", food.nutrition(),
                            String.format(Locale.ROOT, "%.2f", food.saturation())), stack));
            badges.add(new DomainBadge(DomainBadge.Kind.FOOD,
                    Component.translatable("elesora.tooltip.domain.food_details",
                            String.format(Locale.ROOT, "%.1f", food.eatSeconds()), food.effects().size())));
            if (food.canAlwaysEat()) {
                badges.add(new DomainBadge(DomainBadge.Kind.FOOD,
                        Component.translatable("elesora.tooltip.domain.food_always")));
            }
            for (var effect : food.effects().stream().limit(2).toList()) {
                float probability = effect.probability();
                String chance = Float.isFinite(probability) && probability >= 0 && probability <= 1
                        ? String.format(Locale.ROOT, "%.1f%%", probability * 100.0) : "?";
                Component name = Component.translatable(effect.effect().getDescriptionId());
                badges.add(new DomainBadge(DomainBadge.Kind.FOOD,
                        Component.translatable("elesora.tooltip.domain.food_effect", name, chance)));
            }
            if (food.effects().size() > 2) {
                badges.add(new DomainBadge(DomainBadge.Kind.FOOD,
                        Component.translatable("elesora.tooltip.domain.food_more", food.effects().size() - 2)));
            }
            food.usingConvertsTo().ifPresent(remainder -> badges.add(new DomainBadge(DomainBadge.Kind.FOOD,
                    Component.translatable("elesora.tooltip.domain.food_remainder", remainder.getHoverName()))));
        }
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null) {
            int count = 0;
            for (var ignored : potion.getAllEffects()) {
                count++;
            }
            badges.add(new DomainBadge(DomainBadge.Kind.POTION,
                    Component.translatable("elesora.tooltip.domain.potion", count), stack));
        }
        var actualFireworks = stack.get(DataComponents.FIREWORKS);
        var actualStar = stack.get(DataComponents.FIREWORK_EXPLOSION);
        if (actualFireworks != null || actualStar != null) {
            int bursts = actualFireworks != null ? actualFireworks.explosions().size() : 1;
            badges.add(new DomainBadge(DomainBadge.Kind.FIREWORK,
                    Component.translatable("elesora.tooltip.domain.firework_actual", bursts), stack));
        } else {
            FireworkSnapshot firework = FireworkView.of(BuiltInRegistries.ITEM.getKey(stack.getItem()));
            if (firework != null) {
                badges.add(new DomainBadge(DomainBadge.Kind.FIREWORK,
                        Component.translatable("elesora.tooltip.domain.firework", firework.rays(),
                                firework.layers()), stack));
            }
        }
        var structure = stack.get(ElesoraComponents.STRUCTURE.get());
        var heat = stack.get(ElesoraComponents.HEAT.get());
        if (structure != null) {
            Component name = Component.translatable("elesora.tooltip.structure."
                    + structure.kind().name().toLowerCase(Locale.ROOT));
            badges.add(new DomainBadge(DomainBadge.Kind.MATERIAL,
                    Component.translatable("elesora.tooltip.domain.structure", name)));
        }
        if (heat != null && Double.isFinite(heat.temperature()) && heat.temperature() > 0.0) {
            badges.add(new DomainBadge(DomainBadge.Kind.MATERIAL,
                    Component.translatable("elesora.tooltip.domain.heat",
                            String.format(Locale.ROOT, "%.1f", heat.temperature()))));
        }
        return List.copyOf(badges);
    }
}
