package com.agsl.elesora.reaction;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record TransformRules(List<TransformDefinition> transforms) {
    public static final Codec<TransformRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TransformDefinition.CODEC.listOf().fieldOf("transforms").forGetter(TransformRules::transforms)
    ).apply(instance, TransformRules::new));

    public static final TransformRules DEFAULT = new TransformRules(List.of(
            new TransformDefinition(new RuleOperator.Combine(), RulePredicate.always(), 24.0, 9.0, List.of("color_shift")),
            new TransformDefinition(new RuleOperator.Split(), RulePredicate.always(), 40.0, 12.0, List.of("gas_release")),
            new TransformDefinition(new RuleOperator.Add(), RulePredicate.always(), 14.0, 6.0, List.of("color_shift")),
            new TransformDefinition(new RuleOperator.Eliminate(), RulePredicate.always(), 28.0, 10.0, List.of("gas_release")),
            new TransformDefinition(new RuleOperator.Polymerize(), RulePredicate.always(), 35.0, 14.0, List.of("precipitation")),
            new TransformDefinition(new RuleOperator.Ionize(), RulePredicate.always(), 80.0, 20.0, List.of("glow"))
    ));
}
