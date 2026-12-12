package com.agsl.elesora.thermo;

import com.agsl.elesora.substance.compound.Compound;

public final class FreeEnergy {
    private FreeEnergy() {
    }

    public static double enthalpy(Compound compound, Phase phase, ThermoRules rules) {
        TermContext context = new TermContext(compound, phase, rules);
        double total = 0.0;
        for (EnergyTerm term : rules.enthalpyTerms()) {
            total += term.weight() * TermRegistry.evaluate(term.id(), context);
        }
        return round(total);
    }

    public static double entropy(Compound compound, Phase phase, ThermoRules rules) {
        TermContext context = new TermContext(compound, phase, rules);
        double total = 0.0;
        for (EnergyTerm term : rules.entropyTerms()) {
            total += term.weight() * TermRegistry.evaluate(term.id(), context);
        }
        return round(total);
    }

    public static double gibbs(Compound compound, Phase phase, double temperature, ThermoRules rules) {
        double enthalpy = enthalpy(compound, phase, rules);
        double entropy = entropy(compound, phase, rules);
        double ratio = temperature / Math.max(1.0, rules.standardTemperature());
        return round(enthalpy - ratio * entropy * rules.weight("entropy_scale"));
    }

    public static double equilibriumConstant(double deltaG, double temperature, ThermoRules rules) {
        return Math.exp(-deltaG / (rules.gasConstant() * Math.max(1.0, temperature)));
    }

    public static double rate(double activationEnergy, double temperature, ThermoRules rules) {
        return rules.ratePrefactor() * Math.exp(-activationEnergy / (rules.gasConstant() * Math.max(1.0, temperature)));
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
