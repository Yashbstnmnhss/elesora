package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

public record MineralRules(List<String> outputTags) {
    public static final Codec<MineralRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().optionalFieldOf("output_tags", List.of()).forGetter(MineralRules::outputTags)
    ).apply(instance, MineralRules::new));

    public static final MineralRules DEFAULT = new MineralRules(List.of());
}
