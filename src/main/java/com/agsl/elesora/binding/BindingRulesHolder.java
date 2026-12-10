package com.agsl.elesora.binding;

public final class BindingRulesHolder {
    private static volatile BindingRules rules = BindingRules.EMPTY;

    private BindingRulesHolder() {
    }

    public static BindingRules get() {
        return rules;
    }

    public static void set(BindingRules value) {
        rules = value == null ? BindingRules.EMPTY : value;
    }
}
