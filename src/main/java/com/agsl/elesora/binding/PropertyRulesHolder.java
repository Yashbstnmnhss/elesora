package com.agsl.elesora.binding;

public final class PropertyRulesHolder {
    private static volatile PropertyRules rules = PropertyRules.DEFAULT;

    private PropertyRulesHolder() {
    }

    public static PropertyRules get() {
        return rules;
    }

    public static void set(PropertyRules value) {
        rules = value == null ? PropertyRules.DEFAULT : value;
    }
}
