package com.agsl.elesora.reaction;

public final class KineticsHolder {
    private static KineticsRules rules = KineticsRules.DEFAULT;

    private KineticsHolder() {
    }

    public static KineticsRules get() {
        return rules;
    }

    public static void set(KineticsRules newRules) {
        rules = newRules;
    }
}
