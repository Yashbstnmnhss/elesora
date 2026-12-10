package com.agsl.elesora.binding;

public final class MassRulesHolder {
    private static volatile MassRules rules = MassRules.DEFAULT;

    private MassRulesHolder() {
    }

    public static MassRules get() {
        return rules;
    }

    public static void set(MassRules value) {
        rules = value == null ? MassRules.DEFAULT : value;
    }
}
