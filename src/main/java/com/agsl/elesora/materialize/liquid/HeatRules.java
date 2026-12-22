package com.agsl.elesora.materialize.liquid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;

public record HeatRules(Map<String, Double> phaseSpecific, double energyScale,
                        double standard, double min, double max, double ambientRelax,
                        double conduction, double biotMax, double insulationMultiplier, Nucleation nucleation) {
    public record Nucleation(double prefactor, double barrierScale,
                             double amorphousDa, double polycrystalDa) {
        public static final Nucleation DEFAULT = new Nucleation(1000.0, 1.0, 1.0, 0.1);

        public static final Codec<Nucleation> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        Codec.DOUBLE.optionalFieldOf("prefactor", DEFAULT.prefactor())
                                .forGetter(Nucleation::prefactor),
                        Codec.DOUBLE.optionalFieldOf("barrier_scale", DEFAULT.barrierScale())
                                .forGetter(Nucleation::barrierScale),
                        Codec.DOUBLE.optionalFieldOf("amorphous_da", DEFAULT.amorphousDa())
                                .forGetter(Nucleation::amorphousDa),
                        Codec.DOUBLE.optionalFieldOf("polycrystal_da", DEFAULT.polycrystalDa())
                                .forGetter(Nucleation::polycrystalDa)
                ).apply(instance, Nucleation::new));
    }

    public static final HeatRules DEFAULT = new HeatRules(
            Map.of("solid", 2.0, "liquid", 4.0, "gas", 1.0, "plasma", 0.5),
            0.08, 300.0, 1.0, 5000.0, 0.02, 0.25, 0.1, 0.15, Nucleation.DEFAULT);

    public static final Codec<HeatRules> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.unboundedMap(Codec.STRING, Codec.DOUBLE)
                            .optionalFieldOf("phase_specific", DEFAULT.phaseSpecific())
                            .forGetter(HeatRules::phaseSpecific),
                    Codec.DOUBLE.optionalFieldOf("energy_scale", DEFAULT.energyScale())
                            .forGetter(HeatRules::energyScale),
                    Codec.DOUBLE.optionalFieldOf("standard", DEFAULT.standard())
                            .forGetter(HeatRules::standard),
                    Codec.DOUBLE.optionalFieldOf("min", DEFAULT.min())
                            .forGetter(HeatRules::min),
                    Codec.DOUBLE.optionalFieldOf("max", DEFAULT.max())
                            .forGetter(HeatRules::max),
                    Codec.DOUBLE.optionalFieldOf("ambient_relax", DEFAULT.ambientRelax())
                            .forGetter(HeatRules::ambientRelax),
                    Codec.DOUBLE.optionalFieldOf("conduction", DEFAULT.conduction())
                            .forGetter(HeatRules::conduction),
                    Codec.DOUBLE.optionalFieldOf("biot_max", DEFAULT.biotMax())
                            .forGetter(HeatRules::biotMax),
                    Codec.DOUBLE.optionalFieldOf("insulation_multiplier", DEFAULT.insulationMultiplier())
                            .forGetter(HeatRules::insulationMultiplier),
                    Nucleation.CODEC.optionalFieldOf("nucleation", DEFAULT.nucleation())
                            .forGetter(HeatRules::nucleation)
            ).apply(instance, HeatRules::new));

    public double clamp(double temperature) {
        return Math.max(min, Math.min(max, temperature));
    }

    public static final class Holder {
        private static volatile HeatRules rules = DEFAULT;

        private Holder() {
        }

        public static HeatRules get() {
            return rules;
        }

        public static void set(HeatRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }
}
