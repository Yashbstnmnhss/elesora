package com.agsl.elesora.substance.element;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ElementTintRules(
        double hueAffinity, double hueEnergy, double hueReactivity, double hueCohesion,
        double saturationBase, double saturationScale, double saturationMax,
        double brightnessBase, double brightnessScale, double brightnessMax
) {
    public static final ElementTintRules DEFAULT = new ElementTintRules(
            0.137, 0.089, 0.053, 0.031, 0.32, 0.045, 0.45, 0.52, 0.038, 0.38);

    public static final Codec<ElementTintRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("hue_affinity", 0.137).forGetter(ElementTintRules::hueAffinity),
            Codec.DOUBLE.optionalFieldOf("hue_energy", 0.089).forGetter(ElementTintRules::hueEnergy),
            Codec.DOUBLE.optionalFieldOf("hue_reactivity", 0.053).forGetter(ElementTintRules::hueReactivity),
            Codec.DOUBLE.optionalFieldOf("hue_cohesion", 0.031).forGetter(ElementTintRules::hueCohesion),
            Codec.DOUBLE.optionalFieldOf("saturation_base", 0.32).forGetter(ElementTintRules::saturationBase),
            Codec.DOUBLE.optionalFieldOf("saturation_scale", 0.045).forGetter(ElementTintRules::saturationScale),
            Codec.DOUBLE.optionalFieldOf("saturation_max", 0.45).forGetter(ElementTintRules::saturationMax),
            Codec.DOUBLE.optionalFieldOf("brightness_base", 0.52).forGetter(ElementTintRules::brightnessBase),
            Codec.DOUBLE.optionalFieldOf("brightness_scale", 0.038).forGetter(ElementTintRules::brightnessScale),
            Codec.DOUBLE.optionalFieldOf("brightness_max", 0.38).forGetter(ElementTintRules::brightnessMax)
    ).apply(instance, ElementTintRules::new));
}
