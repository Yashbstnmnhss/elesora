package com.agsl.elesora.container;

import com.agsl.elesora.binding.PorosityRules;

public final class InsulationModel {
    private InsulationModel() {
    }

    public static double porosityConductivity(double solidConductivity, double porosity) {
        PorosityRules rules = PorosityRules.Holder.get();
        double solid = Math.max(0.0, solidConductivity);
        double gas = clamp01(porosity);
        return solid * Math.pow(1.0 - gas, rules.conductivityExponent())
                + rules.gasConductivity() * gas;
    }

    public static boolean insulating(double conductivity, double threshold) {
        return conductivity < threshold;
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
