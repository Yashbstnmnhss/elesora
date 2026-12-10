package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ContinuityRules(double lambda, int neighbors, double maxDistance,
                              double tieEpsilon, double refineEpsilon) {
    public static final Codec<ContinuityRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("lambda", 0.25).forGetter(ContinuityRules::lambda),
            Codec.INT.optionalFieldOf("neighbors", 4).forGetter(ContinuityRules::neighbors),
            Codec.DOUBLE.optionalFieldOf("max_distance", 0.35).forGetter(ContinuityRules::maxDistance),
            Codec.DOUBLE.optionalFieldOf("tie_epsilon", 0.08).forGetter(ContinuityRules::tieEpsilon),
            Codec.DOUBLE.optionalFieldOf("refine_epsilon", 0.05).forGetter(ContinuityRules::refineEpsilon)
    ).apply(instance, ContinuityRules::new));

    public static final ContinuityRules DEFAULT = new ContinuityRules(0.25, 4, 0.35, 0.08, 0.05);
}
