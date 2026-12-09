package com.agsl.elesora.thermo;

public final class ThermoHolder {
    private static ThermoRules rules = ThermoRules.DEFAULT;

    private ThermoHolder() {
    }

    public static ThermoRules get() {
        return rules;
    }

    public static void set(ThermoRules newRules) {
        rules = newRules;
    }
}
