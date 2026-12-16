package com.agsl.elesora.container;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ContainerSpec(String kind, double conductance, double capacity) {
    public static final Codec<ContainerSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("kind").forGetter(ContainerSpec::kind),
            Codec.DOUBLE.optionalFieldOf("conductance", 0.5).forGetter(ContainerSpec::conductance),
            Codec.DOUBLE.optionalFieldOf("capacity", 1.0).forGetter(ContainerSpec::capacity)
    ).apply(instance, ContainerSpec::new));

    public ContainerSpec(String kind, double conductance) {
        this(kind, conductance, 1.0);
    }
}
