package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ExtractionRules(double mediumFraction, double distributionExponent,
                              double equilibriumRatio) {
    private static final String RESOURCE = "data/elesora/rules/extraction.json";

    private static final Codec<ExtractionRules> STRICT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("medium_fraction").forGetter(ExtractionRules::mediumFraction),
            Codec.DOUBLE.fieldOf("distribution_exponent").forGetter(ExtractionRules::distributionExponent),
            Codec.DOUBLE.fieldOf("equilibrium_ratio").forGetter(ExtractionRules::equilibriumRatio)
    ).apply(instance, ExtractionRules::new));

    public static final ExtractionRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<ExtractionRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);

    public ExtractionRules {
        mediumFraction = Math.max(1.0e-6, Math.min(1.0, mediumFraction));
        distributionExponent = Math.max(1.0e-6, Math.min(8.0, distributionExponent));
        equilibriumRatio = Math.max(0.0, equilibriumRatio);
    }

    public static final class Holder {
        private static volatile ExtractionRules rules = DEFAULT;

        private Holder() {
        }

        public static ExtractionRules get() {
            return rules;
        }

        public static void set(ExtractionRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }
}
