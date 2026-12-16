package com.agsl.elesora.binding;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public record PorosityRules(Map<String, Double> base, double ring, double branch,
                            double packing, double min, double max, double opaque,
                            double gasConductivity, double conductivityExponent) {
    private static final String RESOURCE = "data/elesora/rules/porosity.json";
    private static final Codec<PorosityRules> STRICT_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("base")
                            .forGetter(PorosityRules::base),
                    Codec.DOUBLE.fieldOf("ring").forGetter(PorosityRules::ring),
                    Codec.DOUBLE.fieldOf("branch").forGetter(PorosityRules::branch),
                    Codec.DOUBLE.fieldOf("packing").forGetter(PorosityRules::packing),
                    Codec.DOUBLE.fieldOf("min").forGetter(PorosityRules::min),
                    Codec.DOUBLE.fieldOf("max").forGetter(PorosityRules::max),
                    Codec.DOUBLE.fieldOf("opaque").forGetter(PorosityRules::opaque),
                    Codec.DOUBLE.fieldOf("gas_conductivity").forGetter(PorosityRules::gasConductivity),
                    Codec.DOUBLE.fieldOf("conductivity_exponent")
                            .forGetter(PorosityRules::conductivityExponent)
            ).apply(instance, PorosityRules::new));

    public static final PorosityRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<PorosityRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);

    public static final class Holder {
        private static volatile PorosityRules rules = DEFAULT;
        private static final AtomicLong REVISION = new AtomicLong();

        private Holder() {
        }

        public static PorosityRules get() {
            return rules;
        }

        public static void set(PorosityRules value) {
            rules = value == null ? DEFAULT : value;
            REVISION.incrementAndGet();
        }

        public static long revision() {
            return REVISION.get();
        }
    }
}
