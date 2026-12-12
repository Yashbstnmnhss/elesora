package com.agsl.elesora.materialize.gas.engine;

public final class GasRulesHolder {
    private static volatile GasRules rules = GasRules.DEFAULT;

    private GasRulesHolder() {
    }

    public static GasRules get() {
        return rules;
    }

    public static void set(GasRules value) {
        rules = value == null ? GasRules.DEFAULT : value;
    }

    public static void clear() {
        rules = GasRules.DEFAULT;
    }
}
