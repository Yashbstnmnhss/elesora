package com.agsl.elesora.container;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ContainerSpec(String kind, double conductance) {
    public static final Codec<ContainerSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("kind").forGetter(ContainerSpec::kind),
            Codec.DOUBLE.optionalFieldOf("conductance", 0.5).forGetter(ContainerSpec::conductance)
    ).apply(instance, ContainerSpec::new));
}
