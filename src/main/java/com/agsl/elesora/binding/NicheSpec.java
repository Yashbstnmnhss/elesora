package com.agsl.elesora.binding;

import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record NicheSpec(String id, Map<String, Double> min, Map<String, Double> max) {
    public static final Codec<NicheSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(NicheSpec::id),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("min", Map.of())
                    .forGetter(NicheSpec::min),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("max", Map.of())
                    .forGetter(NicheSpec::max)
    ).apply(instance, NicheSpec::new));

    public static final Codec<List<NicheSpec>> LIST_CODEC = CODEC.listOf();

    public boolean accepts(Map<String, Double> axes) {
        for (Map.Entry<String, Double> entry : min.entrySet()) {
            if (axes.getOrDefault(entry.getKey(), 0.0) < entry.getValue()) {
                return false;
            }
        }
        for (Map.Entry<String, Double> entry : max.entrySet()) {
            if (axes.getOrDefault(entry.getKey(), 0.0) > entry.getValue()) {
                return false;
            }
        }
        return true;
    }
}
