package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;

public record ItemBindingSpec(String family, Map<String, Double> profile) {
    public static final Codec<ItemBindingSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("family", "").forGetter(ItemBindingSpec::family),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("profile", Map.of())
                    .forGetter(ItemBindingSpec::profile)
    ).apply(instance, ItemBindingSpec::new));
}
