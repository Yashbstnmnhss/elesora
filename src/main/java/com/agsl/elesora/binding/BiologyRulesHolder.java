package com.agsl.elesora.binding;

public final class BiologyRulesHolder {
    private static volatile BiologyRules rules = BiologyRules.DEFAULT;

    private BiologyRulesHolder() {
    }

    public static BiologyRules get() {
        return rules;
    }

    public static void set(BiologyRules value) {
        rules = value == null ? BiologyRules.DEFAULT : value;
    }
}
