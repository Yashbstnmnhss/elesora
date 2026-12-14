package com.agsl.elesora.thermo;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;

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

    public double weight(String key) {
        return phaseWeights.getOrDefault(key, 0.0);
    }
}
