package com.agsl.elesora.reaction;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record TransformDefinition(
        RuleOperator operator,
        RulePredicate when,
        double eaBase,
        double catalystReduction,
        List<String> observables
) {
    public static final Codec<TransformDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            RuleOperator.CODEC.fieldOf("operator").forGetter(TransformDefinition::operator),
            RulePredicate.CODEC.optionalFieldOf("when", RulePredicate.always()).forGetter(TransformDefinition::when),
            Codec.DOUBLE.fieldOf("ea_base").forGetter(TransformDefinition::eaBase),
            Codec.DOUBLE.fieldOf("catalyst_reduction").forGetter(TransformDefinition::catalystReduction),
            Codec.STRING.listOf().fieldOf("observables").forGetter(TransformDefinition::observables)
    ).apply(instance, TransformDefinition::new));
}
