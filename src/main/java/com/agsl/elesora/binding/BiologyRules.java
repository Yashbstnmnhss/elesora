package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public record BiologyRules(double cohesion, double reactivity, double energy,
                           double smallMax, double mediumMax,
                           int backboneSmall, int backboneMedium, int backboneLarge,
                           List<String> modifierTags, String backboneRole, String traceRole,
                           ResourceLocation defaultEnvironment) {
    public static final Codec<BiologyRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("cohesion", 2.0).forGetter(BiologyRules::cohesion),
            Codec.DOUBLE.optionalFieldOf("reactivity", 6.0).forGetter(BiologyRules::reactivity),
            Codec.DOUBLE.optionalFieldOf("energy", 3.0).forGetter(BiologyRules::energy),
            Codec.DOUBLE.optionalFieldOf("size_small_max", 0.6).forGetter(BiologyRules::smallMax),
            Codec.DOUBLE.optionalFieldOf("size_medium_max", 1.2).forGetter(BiologyRules::mediumMax),
            Codec.INT.optionalFieldOf("backbone_small", 1).forGetter(BiologyRules::backboneSmall),
            Codec.INT.optionalFieldOf("backbone_medium", 2).forGetter(BiologyRules::backboneMedium),
            Codec.INT.optionalFieldOf("backbone_large", 3).forGetter(BiologyRules::backboneLarge),
            Codec.STRING.listOf().optionalFieldOf("modifier_tags", List.of("toxic", "gel", "membrane"))
                    .forGetter(BiologyRules::modifierTags),
            Codec.STRING.optionalFieldOf("backbone_role", "elesora:backbone")
                    .forGetter(BiologyRules::backboneRole),
            Codec.STRING.optionalFieldOf("trace_role", "elesora:trace")
                    .forGetter(BiologyRules::traceRole),
            ResourceLocation.CODEC.optionalFieldOf("default_environment",
                            ResourceLocation.parse("elesora:arid"))
                    .forGetter(BiologyRules::defaultEnvironment)
    ).apply(instance, BiologyRules::new));

    public static final BiologyRules DEFAULT = new BiologyRules(2.0, 6.0, 3.0, 0.6, 1.2, 1, 2, 3,
            List.of("toxic", "gel", "membrane"), "elesora:backbone", "elesora:trace",
            ResourceLocation.parse("elesora:arid"));
}
