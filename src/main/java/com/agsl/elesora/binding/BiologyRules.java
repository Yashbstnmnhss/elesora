package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record BiologyRules(double cohesion, double reactivity, double energy) {
    public static final Codec<BiologyRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("cohesion", 2.0).forGetter(BiologyRules::cohesion),
            Codec.DOUBLE.optionalFieldOf("reactivity", 6.0).forGetter(BiologyRules::reactivity),
            Codec.DOUBLE.optionalFieldOf("energy", 3.0).forGetter(BiologyRules::energy)
    ).apply(instance, BiologyRules::new));

    public static final BiologyRules DEFAULT = new BiologyRules(2.0, 6.0, 3.0);
}
