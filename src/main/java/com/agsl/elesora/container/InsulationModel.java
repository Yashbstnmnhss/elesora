package com.agsl.elesora.container;

import com.agsl.elesora.binding.PorosityRules;
import com.agsl.elesora.materialize.liquid.HeatRules;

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

    public static double surfaceArea(double volume) {
        double clamped = Math.max(1.0e-9, volume);
        return 6.0 * Math.pow(clamped, 2.0 / 3.0);
    }

    public static double conductance(double heatTransferCoefficient, double area) {
        return Math.max(0.0, heatTransferCoefficient) * Math.max(0.0, area);
    }

    public static double characteristicLength(double volume, double area) {
        return area <= 1.0e-9 ? 0.0 : Math.max(0.0, volume) / area;
    }

    public static double biotNumber(double heatTransferCoefficient, double characteristicLength,
                                    double solidConductivity) {
        return solidConductivity <= 1.0e-9 ? Double.POSITIVE_INFINITY
                : Math.max(0.0, heatTransferCoefficient) * Math.max(0.0, characteristicLength)
                / solidConductivity;
    }

    public static boolean lumpedValid(double biot, double maximum) {
        return biot <= maximum;
    }

    public static boolean lumpedValid(double biot) {
        return lumpedValid(biot, HeatRules.Holder.get().biotMax());
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
