package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

public record ClassRule(String name, List<String> tags) {
    public static final Codec<ClassRule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("class").forGetter(ClassRule::name),
            Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(ClassRule::tags)
    ).apply(instance, ClassRule::new));
}
