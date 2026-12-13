package com.agsl.elesora.substance.element;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

public record TagRules(List<TagDefinition> tags) {
    public static final Codec<TagRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TagDefinition.CODEC.listOf().fieldOf("tags").forGetter(TagRules::tags)
    ).apply(instance, TagRules::new));

    public static final TagRules DEFAULT = new TagRules(List.of(
            new TagDefinition("conductive", "electrical",
                    List.of(8, 2, 1, 1, 1, 1, 1, 1),
                    Map.of("conductivity", 1.0, "hardness", -0.2), List.of("insulating"), Map.of()),
            new TagDefinition("insulating", "electrical",
                    List.of(1, 1, 1, 1, 1, 1, 1, 6),
                    Map.of("insulation", 1.0), List.of(), Map.of()),
            new TagDefinition("hard", "mechanical",
                    List.of(1, 8, 2, 2, 1, 1, 1, 1),
                    Map.of("hardness", 1.0, "blast_resistance", 0.5), List.of(), Map.of()),
            new TagDefinition("catalytic", "reaction",
                    List.of(1, 1, 8, 2, 2, 1, 1, 1),
                    Map.of("catalysis", 1.0), List.of(), Map.of()),
            new TagDefinition("skeletal", "structural",
                    List.of(1, 1, 2, 8, 2, 1, 1, 1),
                    Map.of("strength", 1.0), List.of(), Map.of()),
            new TagDefinition("toxic", "biological",
                    List.of(1, 1, 1, 2, 8, 2, 1, 1),
                    Map.of("poison", 1.0), List.of("antidote"),
                    Map.of("toxic+volatile", Map.of("poison", 0.5, "volatility", 0.5))),
            new TagDefinition("antidote", "biological",
                    List.of(1, 1, 1, 1, 1, 1, 2, 1),
                    Map.of("antidote", 1.0), List.of(), Map.of()),
            new TagDefinition("luminescent", "optical",
                    List.of(1, 1, 1, 1, 2, 8, 1, 1),
                    Map.of("light", 1.0), List.of(), Map.of()),
            new TagDefinition("volatile", "thermal",
                    List.of(1, 1, 1, 1, 2, 1, 8, 1),
                    Map.of("volatility", 1.0), List.of(), Map.of()),
            new TagDefinition("inert", "reaction",
                    List.of(1, 1, 1, 1, 1, 1, 1, 8),
                    Map.of("stability", 1.0), List.of(), Map.of())
    ));
}
