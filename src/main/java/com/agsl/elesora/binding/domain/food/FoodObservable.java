package com.agsl.elesora.binding.domain.food;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public record FoodObservable(int nutrition, double saturation, List<Effect> effects,
                             ResourceLocation returnedContainer) {
    public static Optional<FoodObservable> of(int nutrition, double saturation,
                                              List<String> effectIds, List<Float> weights,
                                              ResourceLocation returnedContainer, boolean blockItem) {
        if (blockItem) {
            return Optional.empty();
        }
        List<Effect> effects = new ArrayList<>();
        for (int i = 0; i < Math.min(effectIds.size(), weights.size()); i++) {
            ResourceLocation effect = ResourceLocation.tryParse(effectIds.get(i));
            if (effect != null) {
                effects.add(new Effect(effect, Math.max(0.0f, weights.get(i))));
            }
        }
        effects.sort(Comparator.comparing(Effect::effect).thenComparing(Effect::weight));
        return Optional.of(new FoodObservable(Math.max(0, Math.min(20, nutrition)),
                Math.max(0.0, saturation), List.copyOf(effects), returnedContainer));
    }

    public record Effect(ResourceLocation effect, float weight) {
    }
}
