package com.agsl.elesora.thermo;

import com.agsl.elesora.substance.compound.Compound;

import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

public final class FreeEnergy {
    private FreeEnergy() {
    }

    public static double enthalpy(Compound compound, Phase phase, ThermoRules rules) {
        return compound.enthalpy(phase, rules);
    }

    public static double entropy(Compound compound, Phase phase, ThermoRules rules) {
        return compound.entropy(phase, rules);
    }

    public static double weightedSum(List<EnergyTerm> terms, ToDoubleFunction<String> values) {
        double total = 0.0;
        for (EnergyTerm term : terms) {
            total += term.weight() * values.applyAsDouble(term.id());
        }
        return round(total);
    }

    public static double gibbs(Compound compound, Phase phase, double temperature, ThermoRules rules) {
        return gibbsFrom(enthalpy(compound, phase, rules), entropy(compound, phase, rules), temperature, rules);
    }

    public static double gibbsFrom(double enthalpy, double entropy, double temperature, ThermoRules rules) {
        double ratio = temperature / Math.max(1.0, rules.standardTemperature());
        return round(enthalpy - ratio * entropy * rules.weight("entropy_scale"));
    }

    public static double mixingEntropy(Map<String, Double> fractions, ThermoRules rules) {
        if (fractions == null || fractions.size() < 2) {
            return 0.0;
        }
        double total = 0.0;
        for (double fraction : fractions.values()) {
            if (fraction > 0.0) {
                total += fraction;
            }
        }
        if (total <= 0.0) {
            return 0.0;
        }
        double terms = 0.0;
        for (double fraction : fractions.values()) {
            double share = fraction / total;
            if (share > 0.0) {
                terms -= share * Math.log(share);
            }
        }
        return round(terms * rules.gasConstant() * mixWeight(rules));
    }

    public static double mixingGibbs(Map<String, Double> fractions, double temperature,
                                     ThermoRules rules) {
        return round(-temperature * mixingEntropy(fractions, rules));
    }

    private static double mixWeight(ThermoRules rules) {
        for (EnergyTerm term : rules.entropyTerms()) {
            if ("mix".equals(term.id())) {
                return term.weight();
            }
        }
        return 0.0;
    }

    public static double equilibriumConstant(double deltaG, double temperature, ThermoRules rules) {
        return equilibriumConstant(deltaG, temperature, rules, 1.0);
    }

    public static double equilibriumConstant(double standardDeltaG, double temperature,
                                             ThermoRules rules, double reactionQuotient) {
        double quotient = reactionQuotient > 0.0 ? reactionQuotient : 1.0;
        return Math.exp(-standardDeltaG / (rules.gasConstant() * Math.max(1.0, temperature)))
                / quotient;
    }

    public static double reactionGibbs(double standardDeltaG, double temperature,
                                       ThermoRules rules, double reactionQuotient) {
        double quotient = reactionQuotient > 0.0 ? reactionQuotient : 1.0;
        return standardDeltaG + rules.gasConstant() * Math.max(1.0, temperature)
                * Math.log(quotient);
    }

    public static double reactionQuotient(int reactantSpecies, int productSpecies,
                                          double pressure, double standardPressure) {
        int delta = Math.max(0, productSpecies) - Math.max(0, reactantSpecies);
        if (delta == 0) {
            return 1.0;
        }
        double reference = standardPressure > 0.0 ? standardPressure : 1.0;
        double ratio = Math.max(1.0e-6, pressure) / reference;
        return Math.pow(ratio, delta);
    }

    public static double rate(double activationEnergy, double temperature, ThermoRules rules) {
        return rules.ratePrefactor() * Math.exp(-activationEnergy / (rules.gasConstant() * Math.max(1.0, temperature)));
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
