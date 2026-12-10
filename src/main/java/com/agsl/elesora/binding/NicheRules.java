package com.agsl.elesora.binding;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record NicheRules(List<NicheSpec> niches) {
    public static final Codec<NicheRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            NicheSpec.CODEC.listOf().optionalFieldOf("niches", List.of()).forGetter(NicheRules::niches)
    ).apply(instance, NicheRules::new));

    public static final NicheRules EMPTY = new NicheRules(List.of());
}
