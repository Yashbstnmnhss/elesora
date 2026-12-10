package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record PropertyRules(double hardnessToCohesion, double lightToEnergy, double baseReactivity) {
    public static final Codec<PropertyRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("hardness_to_cohesion", 1.2).forGetter(PropertyRules::hardnessToCohesion),
            Codec.DOUBLE.optionalFieldOf("light_to_energy", 1.5).forGetter(PropertyRules::lightToEnergy),
            Codec.DOUBLE.optionalFieldOf("base_reactivity", 2.0).forGetter(PropertyRules::baseReactivity)
    ).apply(instance, PropertyRules::new));

    public static final PropertyRules DEFAULT = new PropertyRules(1.2, 1.5, 2.0);

    public double cohesionOf(double hardness) {
        return clamp(hardness * hardnessToCohesion);
    }

    public double energyOf(double light) {
        return clamp(light * lightToEnergy);
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(10.0, value));
    }
}
