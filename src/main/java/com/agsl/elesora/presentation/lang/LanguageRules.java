package com.agsl.elesora.presentation.lang;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record LanguageRules(List<String> codes) {
    public static final Codec<LanguageRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().fieldOf("codes").forGetter(LanguageRules::codes)
    ).apply(instance, LanguageRules::new));

    public static final LanguageRules DEFAULT = new LanguageRules(List.of("en", "zh_cn"));
}
