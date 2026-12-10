package com.agsl.elesora.binding;

import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record VolumeRules(double fallback, Map<String, Double> tags) {
    public static final Codec<VolumeRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("default", 1.0).forGetter(VolumeRules::fallback),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("tags", Map.of())
                    .forGetter(VolumeRules::tags)
    ).apply(instance, VolumeRules::new));

    public static final VolumeRules DEFAULT = new VolumeRules(1.0, Map.of());
}
