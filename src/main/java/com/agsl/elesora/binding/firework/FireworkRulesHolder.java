package com.agsl.elesora.binding.firework;

public final class FireworkRulesHolder {
    private static volatile FireworkRules rules = FireworkRules.EMPTY;

    private FireworkRulesHolder() {
    }

    public static FireworkRules get() {
        return rules;
    }

    public static void set(FireworkRules value) {
        rules = value == null ? FireworkRules.EMPTY : value;
    }
}
