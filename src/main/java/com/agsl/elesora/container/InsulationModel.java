package com.agsl.elesora.container;

public final class InsulationModel {
    private static final double GAS_PHASE_CONDUCTIVITY = 0.03;
    private static final double POROSITY_EXPONENT = 1.5;

    private InsulationModel() {
    }

    public static double porosityConductivity(double solidConductivity, double porosity) {
        double solid = Math.max(0.0, solidConductivity);
        double gas = clamp01(porosity);
        return solid * Math.pow(1.0 - gas, POROSITY_EXPONENT) + GAS_PHASE_CONDUCTIVITY * gas;
    }

    public static boolean insulating(double conductivity, double threshold) {
        return conductivity < threshold;
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
