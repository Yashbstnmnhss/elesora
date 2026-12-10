package com.agsl.elesora.binding;

import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record Observables(Map<String, Double> weights) {
    public static final Codec<Observables> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("observables")
                    .forGetter(Observables::weights)
    ).apply(instance, Observables::new));

    public static final Observables EMPTY = new Observables(Map.of());
}
