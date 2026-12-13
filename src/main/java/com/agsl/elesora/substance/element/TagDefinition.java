package com.agsl.elesora.substance.element;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

public record TagDefinition(
        String id,
        String category,
        List<Integer> groupWeights,
        Map<String, Double> effects,
        List<String> antagonists,
        Map<String, Map<String, Double>> synergies
) {
    public static final Codec<TagDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(TagDefinition::id),
            Codec.STRING.fieldOf("category").forGetter(TagDefinition::category),
            Codec.INT.listOf().fieldOf("group_weights").forGetter(TagDefinition::groupWeights),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("effects").forGetter(TagDefinition::effects),
            Codec.STRING.listOf().fieldOf("antagonists").forGetter(TagDefinition::antagonists),
            Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.DOUBLE))
                    .fieldOf("synergies").forGetter(TagDefinition::synergies)
    ).apply(instance, TagDefinition::new));
}
