package com.agsl.elesora.thermo;

public final class ThermoHolder {
    private static ThermoRules rules;

    private ThermoHolder() {
    }

    public static ThermoRules get() {
        if (rules == null) {
            throw new IllegalStateException("thermo rules are not loaded (data/elesora/rules/thermodynamics.json)");
        }
        return rules;
    }

    public static void set(ThermoRules newRules) {
        rules = newRules;
    }
}
