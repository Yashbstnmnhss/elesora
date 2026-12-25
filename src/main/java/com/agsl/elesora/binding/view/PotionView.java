package com.agsl.elesora.binding.view;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PotionView {
    private PotionView() {
    }

    public static Map<ResourceLocation, Variant> variants() {
        Map<ResourceLocation, Variant> variants = new LinkedHashMap<>();
        for (Potion potion : BuiltInRegistries.POTION) {
            ResourceLocation id = BuiltInRegistries.POTION.getKey(potion);
            List<MobEffectInstance> effects = potion.getEffects();
            variants.put(id, new Variant(id, effects.size(), concentration(effects),
                    effects.isEmpty()));
        }
        return Map.copyOf(variants);
    }

    private static double concentration(List<MobEffectInstance> effects) {
        if (effects.isEmpty()) {
            return 1.0;
        }
        double total = 0.0;
        for (MobEffectInstance effect : effects) {
            total += 1.0 + effect.getAmplifier() + effect.getDuration() / 3600.0;
        }
        return Math.round(total / effects.size() * 100.0) / 100.0;
    }

    public static Map<String, Integer> effectBuckets(Map<ResourceLocation, Variant> variants) {
        Map<String, Integer> buckets = new LinkedHashMap<>();
        buckets.put("no_effects", 0);
        for (Variant variant : variants.values()) {
            if (variant.effectless()) {
                buckets.merge("no_effects", 1, Integer::sum);
            } else {
                buckets.merge("effects=" + variant.effects(), 1, Integer::sum);
            }
        }
        return buckets;
    }

    public static List<String> summary(Map<ResourceLocation, Variant> variants) {
        List<String> samples = new ArrayList<>();
        variants.values().stream()
                .filter(variant -> !variant.effectless())
                .sorted((left, right) -> Double.compare(right.concentration(), left.concentration()))
                .limit(6)
                .forEach(variant -> samples.add(variant.id().getPath()
                        + " effects=" + variant.effects()
                        + " c=" + variant.concentration()));
        return samples;
    }

    public static double averageConcentration(Map<ResourceLocation, Variant> variants) {
        return variants.values().stream()
                .filter(variant -> !variant.effectless())
                .mapToDouble(Variant::concentration)
                .average()
                .orElse(0.0);
    }

    public record Variant(ResourceLocation id, int effects, double concentration, boolean effectless) {
    }
}
