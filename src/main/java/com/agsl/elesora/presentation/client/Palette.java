package com.agsl.elesora.presentation.client;

import com.agsl.elesora.substance.element.ElementTintRules;
import com.agsl.elesora.thermo.Phase;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Locale;
import java.util.Map;

public record Palette(Map<String, String> phaseColors, ElementTintRules element, BondTint bond, AtomSize atom) {
    private static final Map<String, String> DEFAULT_PHASE = Map.of(
            "solid", "#3E5C76",
            "liquid", "#2E6F95",
            "gas", "#356B6B",
            "plasma", "#6B3E8E"
    );
    public static final Codec<Palette> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("phase_colors", DEFAULT_PHASE)
                    .forGetter(Palette::phaseColors),
            ElementTintRules.CODEC.optionalFieldOf("element", ElementTintRules.DEFAULT)
                    .forGetter(Palette::element),
            BondTint.CODEC.optionalFieldOf("bond", new BondTint(0.52, 0.041, 0.037, 0.011,
                    0.20, 0.035, 0.06, 0.62, 0.40, 0.05, 0.012, 0.80)).forGetter(Palette::bond),
            AtomSize.CODEC.optionalFieldOf("atom", new AtomSize(0.42, 1.10, 0.06, 0.25))
                    .forGetter(Palette::atom)
    ).apply(instance, Palette::new));
    public static final Palette DEFAULT = new Palette(
            DEFAULT_PHASE,
            ElementTintRules.DEFAULT,
            new BondTint(0.52, 0.041, 0.037, 0.011, 0.20, 0.035, 0.06, 0.62, 0.40, 0.05, 0.012, 0.80),
            new AtomSize(0.42, 1.10, 0.06, 0.25)
    );

    public static int parse(String hex) {
        String value = hex.startsWith("#") ? hex.substring(1) : hex;
        try {
            return 0xFF000000 | Integer.parseInt(value, 16);
        } catch (NumberFormatException e) {
            return 0xFFFFFFFF;
        }
    }

    public int phaseColor(Phase phase) {
        String hex = phaseColors.getOrDefault(phase.name().toLowerCase(Locale.ROOT), "#FFFFFF");
        return parse(hex);
    }

    public record BondTint(
            double hueBase, double hueDelta, double hueOrder, double hueEnergy,
            double saturationBase, double saturationDelta, double saturationOrder, double saturationMax,
            double brightnessBase, double brightnessOrder, double brightnessDelta, double brightnessMax
    ) {
        public static final Codec<BondTint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("hue_base", 0.52).forGetter(BondTint::hueBase),
                Codec.DOUBLE.optionalFieldOf("hue_delta", 0.041).forGetter(BondTint::hueDelta),
                Codec.DOUBLE.optionalFieldOf("hue_order", 0.037).forGetter(BondTint::hueOrder),
                Codec.DOUBLE.optionalFieldOf("hue_energy", 0.011).forGetter(BondTint::hueEnergy),
                Codec.DOUBLE.optionalFieldOf("saturation_base", 0.20).forGetter(BondTint::saturationBase),
                Codec.DOUBLE.optionalFieldOf("saturation_delta", 0.035).forGetter(BondTint::saturationDelta),
                Codec.DOUBLE.optionalFieldOf("saturation_order", 0.06).forGetter(BondTint::saturationOrder),
                Codec.DOUBLE.optionalFieldOf("saturation_max", 0.62).forGetter(BondTint::saturationMax),
                Codec.DOUBLE.optionalFieldOf("brightness_base", 0.40).forGetter(BondTint::brightnessBase),
                Codec.DOUBLE.optionalFieldOf("brightness_order", 0.05).forGetter(BondTint::brightnessOrder),
                Codec.DOUBLE.optionalFieldOf("brightness_delta", 0.012).forGetter(BondTint::brightnessDelta),
                Codec.DOUBLE.optionalFieldOf("brightness_max", 0.80).forGetter(BondTint::brightnessMax)
        ).apply(instance, BondTint::new));
    }

    public record AtomSize(double min, double max, double valenceLift, double valenceLiftMax) {
        public static final Codec<AtomSize> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("min", 0.42).forGetter(AtomSize::min),
                Codec.DOUBLE.optionalFieldOf("max", 1.10).forGetter(AtomSize::max),
                Codec.DOUBLE.optionalFieldOf("valence_lift", 0.06).forGetter(AtomSize::valenceLift),
                Codec.DOUBLE.optionalFieldOf("valence_lift_max", 0.25).forGetter(AtomSize::valenceLiftMax)
        ).apply(instance, AtomSize::new));
    }
}
