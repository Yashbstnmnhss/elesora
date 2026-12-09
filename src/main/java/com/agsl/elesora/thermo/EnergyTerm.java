package com.agsl.elesora.thermo;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record EnergyTerm(String id, double weight) {
    public static final Codec<EnergyTerm> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(EnergyTerm::id),
            Codec.DOUBLE.fieldOf("weight").forGetter(EnergyTerm::weight)
    ).apply(instance, EnergyTerm::new));
}
