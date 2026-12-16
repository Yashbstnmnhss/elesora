package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;

public record EnchantRules(
        Map<String, Double> capacityWeights,
        Map<String, Double> structures,
        double vanillaScale,
        double tolerance,
        String unknown,
        Map<String, String> effects
) {
    public static final Codec<EnchantRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("capacity_weights")
                    .forGetter(EnchantRules::capacityWeights),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("structures")
                    .forGetter(EnchantRules::structures),
            Codec.DOUBLE.fieldOf("vanilla_scale").forGetter(EnchantRules::vanillaScale),
            Codec.DOUBLE.fieldOf("tolerance").forGetter(EnchantRules::tolerance),
            Codec.STRING.fieldOf("unknown").forGetter(EnchantRules::unknown),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("effects")
                    .forGetter(EnchantRules::effects)
    ).apply(instance, EnchantRules::new));

    public static final class Holder {
        private static volatile EnchantRules rules;

        private Holder() {
        }

        public static void set(EnchantRules value) {
            rules = value;
        }

        public static EnchantRules current() {
            return rules;
        }
    }

    public double weight(String axis) {
        Double value = capacityWeights.get(axis);
        return value == null ? 0.0 : value;
    }

    public double crystallinity(StructureKind kind) {
        if (kind == null) {
            return 0.0;
        }
        Double value = structures.get(kind.name());
        return value == null ? 0.0 : value;
    }

    public String attribute(String enchantmentId) {
        String value = effects.get(enchantmentId);
        return value == null || value.isEmpty() ? unknown : value;
    }
}
