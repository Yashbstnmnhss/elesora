package com.agsl.elesora.materialize.form;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;

public record FormCapabilitiesRules(
        Electrical electrical,
        Explosive explosive,
        Map<String, Capability> capabilities
) {
    private static final String RESOURCE = "data/elesora/rules/form_capabilities.json";
    private static final Codec<FormCapabilitiesRules> STRICT_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Electrical.CODEC.fieldOf("electrical").forGetter(FormCapabilitiesRules::electrical),
                    Explosive.CODEC.fieldOf("explosive").forGetter(FormCapabilitiesRules::explosive),
                    Codec.unboundedMap(Codec.STRING, Capability.CODEC).fieldOf("capabilities")
                            .forGetter(FormCapabilitiesRules::capabilities)
            ).apply(instance, FormCapabilitiesRules::new));

    public static final FormCapabilitiesRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<FormCapabilitiesRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);

    public record Electrical(double maxAttenuation) {
        public static final Codec<Electrical> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        Codec.DOUBLE.fieldOf("max_attenuation").forGetter(Electrical::maxAttenuation)
                ).apply(instance, Electrical::new));
    }

    public record Explosive(double radiusBase, double radiusEnergyScale, double radiusMax) {
        public static final Codec<Explosive> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        Codec.DOUBLE.fieldOf("radius_base").forGetter(Explosive::radiusBase),
                        Codec.DOUBLE.fieldOf("radius_energy_scale").forGetter(Explosive::radiusEnergyScale),
                        Codec.DOUBLE.fieldOf("radius_max").forGetter(Explosive::radiusMax)
                ).apply(instance, Explosive::new));
    }

    public record Capability(
            double minConductivity, double minEnergy, double minFlammability,
            double minHardness, double minThermalConductivity, double minStability,
            double maxPorosity) {
        public static final Codec<Capability> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        Codec.DOUBLE.optionalFieldOf("min_conductivity", -1.0e9)
                                .forGetter(Capability::minConductivity),
                        Codec.DOUBLE.optionalFieldOf("min_energy", -1.0e9)
                                .forGetter(Capability::minEnergy),
                        Codec.DOUBLE.optionalFieldOf("min_flammability", 0.0)
                                .forGetter(Capability::minFlammability),
                        Codec.DOUBLE.optionalFieldOf("min_hardness", -1.0e9)
                                .forGetter(Capability::minHardness),
                        Codec.DOUBLE.optionalFieldOf("min_thermal_conductivity", -1.0e9)
                                .forGetter(Capability::minThermalConductivity),
                        Codec.DOUBLE.optionalFieldOf("min_stability", -1.0e9)
                                .forGetter(Capability::minStability),
                        Codec.DOUBLE.optionalFieldOf("max_porosity", 1.0)
                                .forGetter(Capability::maxPorosity)
                ).apply(instance, Capability::new));
    }

    public static final class Holder {
        private static volatile FormCapabilitiesRules rules = DEFAULT;

        private Holder() {
        }

        public static FormCapabilitiesRules get() {
            return rules;
        }

        public static void set(FormCapabilitiesRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }
}
