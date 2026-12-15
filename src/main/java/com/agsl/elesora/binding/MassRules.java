package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record MassRules(double alpha, double kappa) {
    public static final Codec<MassRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("alpha", 0.6).forGetter(MassRules::alpha),
            Codec.DOUBLE.optionalFieldOf("kappa", 1.0).forGetter(MassRules::kappa)
    ).apply(instance, MassRules::new));

    public static final MassRules DEFAULT = new MassRules(0.6, 1.0);

    public double ventOf(double deficit) {
        return Math.max(0.0, deficit) * alpha;
    }

    public double enthalpyOf(double deficit) {
        return Math.max(0.0, deficit) * (1.0 - alpha) * kappa;
    }
}
