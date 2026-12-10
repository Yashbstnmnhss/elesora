package com.agsl.elesora.thermo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ThermoRules(
        double standardTemperature,
        double standardPressure,
        double gasConstant,
        double ratePrefactor,
        List<EnergyTerm> enthalpyTerms,
        List<EnergyTerm> entropyTerms,
        Map<String, Double> phaseEntropy,
        Map<String, Double> phaseWeights
) {
    public static final Codec<ThermoRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("standard_temperature").forGetter(ThermoRules::standardTemperature),
            Codec.DOUBLE.fieldOf("standard_pressure").forGetter(ThermoRules::standardPressure),
            Codec.DOUBLE.fieldOf("gas_constant").forGetter(ThermoRules::gasConstant),
            Codec.DOUBLE.fieldOf("rate_prefactor").forGetter(ThermoRules::ratePrefactor),
            EnergyTerm.CODEC.listOf().fieldOf("enthalpy_terms").forGetter(ThermoRules::enthalpyTerms),
            EnergyTerm.CODEC.listOf().fieldOf("entropy_terms").forGetter(ThermoRules::entropyTerms),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("phase_entropy").forGetter(ThermoRules::phaseEntropy),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).fieldOf("phase_weights").forGetter(ThermoRules::phaseWeights)
    ).apply(instance, ThermoRules::new));

    public static final ThermoRules DEFAULT = new ThermoRules(
            293.0, 1.0, 0.012, 1000.0,
            List.of(
                    new EnergyTerm("energy", 2.4),
                    new EnergyTerm("cohesion", 0.6),
                    new EnergyTerm("polarity", -1.1),
                    new EnergyTerm("ring", 1.8),
                    new EnergyTerm("network", 2.2)
            ),
            List.of(
                    new EnergyTerm("atom_count", 1.2),
                    new EnergyTerm("molecular", 2.0),
                    new EnergyTerm("ring", -1.5),
                    new EnergyTerm("phase", 1.0)
            ),
            Map.of("solid", 0.0, "liquid", 2.0, "gas", 6.0, "plasma", 12.0),
            defaultPhaseWeights()
    );

    private static Map<String, Double> defaultPhaseWeights() {
        Map<String, Double> weights = new HashMap<>();
        weights.put("melt_base", 150.0);
        weights.put("melt_cohesion", 40.0);
        weights.put("melt_polarity", 12.0);
        weights.put("boil_base", 240.0);
        weights.put("boil_cohesion", 70.0);
        weights.put("boil_mass", 0.4);
        weights.put("boil_pressure", 100.0);
        weights.put("plasma_base", 1800.0);
        weights.put("plasma_energy", 220.0);
        weights.put("stability_base", 10.0);
        weights.put("stability_polarity", 0.6);
        weights.put("stability_cohesion_dev", 0.3);
        weights.put("stability_ring", 1.0);
        weights.put("stability_network", -0.5);
        weights.put("stability_strain", -2.0);
        weights.put("stability_delocalized", 1.2);
        weights.put("stability_crowding", -1.5);
        weights.put("stability_branch", -0.6);
        weights.put("stability_bond_energy", 0.55);
        weights.put("entropy_scale", 0.45);
        return Map.copyOf(weights);
    }

    public double weight(String key) {
        return phaseWeights.getOrDefault(key, 0.0);
    }
}
