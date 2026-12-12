package com.agsl.elesora.substance.element;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record Trend(double base, double perGroup, double perPeriod, double waveAmp, double noise) {
    public static final Codec<Trend> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("base").forGetter(Trend::base),
            Codec.DOUBLE.fieldOf("per_group").forGetter(Trend::perGroup),
            Codec.DOUBLE.fieldOf("per_period").forGetter(Trend::perPeriod),
            Codec.DOUBLE.fieldOf("wave_amp").forGetter(Trend::waveAmp),
            Codec.DOUBLE.fieldOf("noise").forGetter(Trend::noise)
    ).apply(instance, Trend::new));
}
