package com.agsl.elesora.materialize.form;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;

public record FormPropertiesRules(Base base, Map<String, Profile> forms) {
    private static final String RESOURCE = "data/elesora/rules/form_properties.json";
    private static final Codec<FormPropertiesRules> STRICT_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Base.CODEC.fieldOf("base").forGetter(FormPropertiesRules::base),
                    Codec.unboundedMap(Codec.STRING, Profile.CODEC)
                            .optionalFieldOf("forms", Map.of())
                            .forGetter(FormPropertiesRules::forms)
            ).apply(instance, FormPropertiesRules::new));

    public static final FormPropertiesRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<FormPropertiesRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);

    public Profile profile(String formPath) {
        return forms.getOrDefault(formPath, Profile.DEFAULT);
    }

    public record Base(Map<String, Double> values) {
        public static final Codec<Base> CODEC = Codec.unboundedMap(Codec.STRING, Codec.DOUBLE)
                .xmap(Base::new, Base::values);

        public double get(String key) {
            return values.getOrDefault(key, 0.0);
        }

        public int intValue(String key) {
            return (int) Math.round(get(key));
        }
    }

    public record Profile(
            double hardness, double blast, double light, double friction,
            double soundVolume, double soundPitch, double thermalConductivity,
            double heatCapacity, double conductivity, double flammability,
            double minCohesion, double minStability, double maxPorosity, double maxPolarity,
            double maxConductivity, double maxHardness) {
        public static final Profile DEFAULT = new Profile(
                1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0,
                0.0, -1.0e9, 1.0, 1.0e9, 1.0e9, 1.0e9);

        public static final Codec<Profile> CODEC = RecordCodecBuilder.create(instance ->
                instance.group(
                        Codec.DOUBLE.optionalFieldOf("hardness", 1.0).forGetter(Profile::hardness),
                        Codec.DOUBLE.optionalFieldOf("blast", 1.0).forGetter(Profile::blast),
                        Codec.DOUBLE.optionalFieldOf("light", 1.0).forGetter(Profile::light),
                        Codec.DOUBLE.optionalFieldOf("friction", 1.0).forGetter(Profile::friction),
                        Codec.DOUBLE.optionalFieldOf("sound_volume", 1.0).forGetter(Profile::soundVolume),
                        Codec.DOUBLE.optionalFieldOf("sound_pitch", 1.0).forGetter(Profile::soundPitch),
                        Codec.DOUBLE.optionalFieldOf("thermal_conductivity", 1.0)
                                .forGetter(Profile::thermalConductivity),
                        Codec.DOUBLE.optionalFieldOf("heat_capacity", 1.0).forGetter(Profile::heatCapacity),
                        Codec.DOUBLE.optionalFieldOf("conductivity", 1.0).forGetter(Profile::conductivity),
                        Codec.DOUBLE.optionalFieldOf("flammability", 1.0).forGetter(Profile::flammability),
                        Codec.DOUBLE.optionalFieldOf("min_cohesion", 0.0).forGetter(Profile::minCohesion),
                        Codec.DOUBLE.optionalFieldOf("min_stability", -1.0e9).forGetter(Profile::minStability),
                        Codec.DOUBLE.optionalFieldOf("max_porosity", 1.0).forGetter(Profile::maxPorosity),
                        Codec.DOUBLE.optionalFieldOf("max_polarity", 1.0e9).forGetter(Profile::maxPolarity),
                        Codec.DOUBLE.optionalFieldOf("max_conductivity", 1.0e9)
                                .forGetter(Profile::maxConductivity),
                        Codec.DOUBLE.optionalFieldOf("max_hardness", 1.0e9).forGetter(Profile::maxHardness)
                ).apply(instance, Profile::new));
    }

    public static final class Holder {
        private static volatile FormPropertiesRules rules = DEFAULT;

        private Holder() {
        }

        public static FormPropertiesRules get() {
            return rules;
        }

        public static void set(FormPropertiesRules value) {
            rules = value == null ? DEFAULT : value;
        }
    }
}
