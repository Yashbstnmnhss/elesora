package com.agsl.elesora.notation;

public final class NotationRulesHolder {
    private static volatile NotationRegistry registry = NotationRegistry.EMPTY;

    private NotationRulesHolder() {
    }

    public static NotationRegistry registry() {
        return registry;
    }

    public static void set(NotationRules rules) {
        registry = rules == null ? NotationRegistry.EMPTY : rules.registry();
    }
}
