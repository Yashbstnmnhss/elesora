package com.agsl.elesora.binding;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;

public record PorosityRules(Map<String, Double> base, double ring, double branch,
                            double packing, double min, double max, double opaque) {
    public static final PorosityRules DEFAULT = new PorosityRules(
            Map.of("AMORPHOUS", 0.18, "POLYCRYSTAL", 0.10,
                    "SINGLE_CRYSTAL", 0.04, "GRANULAR", 0.35, "FIBROUS", 0.45),
            0.30, 0.20, 0.55, 0.0, 0.95, 0.0);

    public static final Codec<PorosityRules> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.unboundedMap(Codec.STRING, Codec.DOUBLE)
                            .optionalFieldOf("base", DEFAULT.base())
                            .forGetter(PorosityRules::base),
                    Codec.DOUBLE.optionalFieldOf("ring", DEFAULT.ring())
                            .forGetter(PorosityRules::ring),
                    Codec.DOUBLE.optionalFieldOf("branch", DEFAULT.branch())
                            .forGetter(PorosityRules::branch),
                    Codec.DOUBLE.optionalFieldOf("packing", DEFAULT.packing())
                            .forGetter(PorosityRules::packing),
                    Codec.DOUBLE.optionalFieldOf("min", DEFAULT.min())
                            .forGetter(PorosityRules::min),
                    Codec.DOUBLE.optionalFieldOf("max", DEFAULT.max())
                            .forGetter(PorosityRules::max),
                    Codec.DOUBLE.optionalFieldOf("opaque", DEFAULT.opaque())
                            .forGetter(PorosityRules::opaque)
            ).apply(instance, PorosityRules::new));

    public static final class Holder {
        private static volatile PorosityRules rules = DEFAULT;

        private Holder() {
        }

        public static PorosityRules get() {
            return rules;
        }

        public static void set(PorosityRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }
}
