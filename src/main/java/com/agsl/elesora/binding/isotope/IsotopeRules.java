package com.agsl.elesora.binding.isotope;

import com.agsl.elesora.substance.element.isotope.IsotopeParameters;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record IsotopeRules(int minVariants, int maxVariants,
                           double mainMin, double mainMax,
                           double rareMin, double rareMax,
                           double coreJitter, double unstableBelow) {
    public static final IsotopeRules DEFAULT = new IsotopeRules(1, 3,
            0.6, 0.95, 0.01, 0.25, 0.1, 0.2);

    public static final Codec<IsotopeRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("min_variants", 1).forGetter(IsotopeRules::minVariants),
            Codec.INT.optionalFieldOf("max_variants", 3).forGetter(IsotopeRules::maxVariants),
            Codec.DOUBLE.optionalFieldOf("main_min", 0.6).forGetter(IsotopeRules::mainMin),
            Codec.DOUBLE.optionalFieldOf("main_max", 0.95).forGetter(IsotopeRules::mainMax),
            Codec.DOUBLE.optionalFieldOf("rare_min", 0.01).forGetter(IsotopeRules::rareMin),
            Codec.DOUBLE.optionalFieldOf("rare_max", 0.25).forGetter(IsotopeRules::rareMax),
            Codec.DOUBLE.optionalFieldOf("core_jitter", 0.1).forGetter(IsotopeRules::coreJitter),
            Codec.DOUBLE.optionalFieldOf("unstable_below", 0.2).forGetter(IsotopeRules::unstableBelow)
    ).apply(instance, IsotopeRules::new));

    public IsotopeParameters parameters() {
        return new IsotopeParameters(minVariants, maxVariants, mainMin, mainMax,
                rareMin, rareMax, coreJitter, unstableBelow);
    }

    public static void set(IsotopeRules value) {
        IsotopeParameters.set(value == null ? DEFAULT.parameters() : value.parameters());
    }

    public static IsotopeRules get() {
        IsotopeParameters parameters = IsotopeParameters.get();
        return new IsotopeRules(parameters.minVariants(), parameters.maxVariants(),
                parameters.mainMin(), parameters.mainMax(), parameters.rareMin(),
                parameters.rareMax(), parameters.coreJitter(), parameters.unstableBelow());
    }
}
