package com.agsl.elesora.binding;

public final class ContinuityHolder {
    private static volatile ContinuityRules rules = ContinuityRules.DEFAULT;

    private ContinuityHolder() {
    }

    public static ContinuityRules get() {
        return rules;
    }

    public static void set(ContinuityRules value) {
        rules = value == null ? ContinuityRules.DEFAULT : value;
    }
}
