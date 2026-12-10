package com.agsl.elesora.binding;

public final class ObjectRulesHolder {
    private static volatile ObjectRules rules = ObjectRules.DEFAULT;

    private ObjectRulesHolder() {
    }

    public static ObjectRules get() {
        return rules;
    }

    public static void set(ObjectRules value) {
        rules = value == null ? ObjectRules.DEFAULT : value;
    }
}
