package com.agsl.elesora.container;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record HeatSpec(double power, double falloff) {
    public static final Codec<HeatSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("power").forGetter(HeatSpec::power),
            Codec.DOUBLE.fieldOf("falloff").forGetter(HeatSpec::falloff)
    ).apply(instance, HeatSpec::new));
}
