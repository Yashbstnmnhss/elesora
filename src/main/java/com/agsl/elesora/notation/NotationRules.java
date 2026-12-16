package com.agsl.elesora.notation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

public record NotationRules(List<String> tags, Map<String, String> shortcuts) {
    public static final Codec<NotationRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(NotationRules::tags),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("shortcuts", Map.of())
                    .forGetter(NotationRules::shortcuts)
    ).apply(instance, NotationRules::new));

    public static final NotationRules DEFAULT = new NotationRules(List.of(), Map.of());

    public NotationRegistry registry() {
        return new NotationRegistry(tags, shortcuts);
    }
}
