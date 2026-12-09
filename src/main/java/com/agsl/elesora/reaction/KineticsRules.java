package com.agsl.elesora.reaction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record KineticsRules(
        double formationBase,
        double cleavageBase,
        double saturationBase,
        double transferBase,
        double bondEnergyScale,
        double stericPenalty,
        double transferThreshold,
        int maxChannels
) {
    public static final Codec<KineticsRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("formation_base").forGetter(KineticsRules::formationBase),
            Codec.DOUBLE.fieldOf("cleavage_base").forGetter(KineticsRules::cleavageBase),
            Codec.DOUBLE.fieldOf("saturation_base").forGetter(KineticsRules::saturationBase),
            Codec.DOUBLE.fieldOf("transfer_base").forGetter(KineticsRules::transferBase),
            Codec.DOUBLE.fieldOf("bond_energy_scale").forGetter(KineticsRules::bondEnergyScale),
            Codec.DOUBLE.fieldOf("steric_penalty").forGetter(KineticsRules::stericPenalty),
            Codec.DOUBLE.fieldOf("transfer_threshold").forGetter(KineticsRules::transferThreshold),
            Codec.INT.fieldOf("max_channels").forGetter(KineticsRules::maxChannels)
    ).apply(instance, KineticsRules::new));

    public static final KineticsRules DEFAULT = new KineticsRules(
            14.0, 26.0, 10.0, 6.0,
            3.2, 1.4, 2.0, 24
    );
}
