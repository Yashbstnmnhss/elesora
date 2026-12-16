package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public record BiologyRules(double cohesion, double reactivity, double energy,
                           double smallMax, double mediumMax,
                           int backboneSmall, int backboneMedium, int backboneLarge,
                           List<String> modifierTags, String backboneRole, String traceRole,
                           ResourceLocation defaultEnvironment,
                           List<String> plantOrgans, List<String> plantEnvironments,
                           List<String> kingdoms) {
    private static final List<String> DEFAULT_ORGANS = List.of(
            "root", "stem", "wood", "leaf", "fruit", "seed", "flower");
    private static final List<String> DEFAULT_ENVIRONMENTS = List.of(
            "aquatic", "arid", "cold", "temperate", "nether", "end");
    private static final List<String> DEFAULT_KINGDOMS = List.of("plant", "fungus");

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
                    .forGetter(BiologyRules::defaultEnvironment),
            Codec.STRING.listOf().optionalFieldOf("plant_organs", DEFAULT_ORGANS).forGetter(BiologyRules::plantOrgans),
            Codec.STRING.listOf().optionalFieldOf("plant_environments", DEFAULT_ENVIRONMENTS)
                    .forGetter(BiologyRules::plantEnvironments),
            Codec.STRING.listOf().optionalFieldOf("kingdoms", DEFAULT_KINGDOMS).forGetter(BiologyRules::kingdoms)
    ).apply(instance, BiologyRules::new));

    public static final BiologyRules DEFAULT = new BiologyRules(2.0, 6.0, 3.0, 0.6, 1.2, 1, 2, 3,
            List.of("toxic", "gel", "membrane"), "elesora:backbone", "elesora:trace",
            ResourceLocation.parse("elesora:arid"),
            DEFAULT_ORGANS, DEFAULT_ENVIRONMENTS, DEFAULT_KINGDOMS);

    public BiologyRules {
        plantOrgans = List.copyOf(plantOrgans);
        plantEnvironments = List.copyOf(plantEnvironments);
        kingdoms = List.copyOf(kingdoms);
    }
}
