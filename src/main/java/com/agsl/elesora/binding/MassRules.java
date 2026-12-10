package com.agsl.elesora.binding;

import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;

public record MassRules(double alpha, double kappa, double fallbackRetention,
                        Map<ResourceLocation, Double> retention) {
    public static final Codec<MassRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("alpha", 0.6).forGetter(MassRules::alpha),
            Codec.DOUBLE.optionalFieldOf("kappa", 1.0).forGetter(MassRules::kappa),
            Codec.DOUBLE.optionalFieldOf("fallback_retention", 1.0).forGetter(MassRules::fallbackRetention),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE).optionalFieldOf("retention", Map.of())
                    .forGetter(MassRules::retention)
    ).apply(instance, MassRules::new));

    public static final MassRules DEFAULT = new MassRules(0.6, 1.0, 1.0, Map.of());

    public double retentionOf(ResourceLocation recipeType) {
        return retention.getOrDefault(recipeType, fallbackRetention);
    }

    public double ventOf(double deficit) {
        return Math.max(0.0, deficit) * alpha;
    }

    public double enthalpyOf(double deficit) {
        return Math.max(0.0, deficit) * (1.0 - alpha) * kappa;
    }
}
