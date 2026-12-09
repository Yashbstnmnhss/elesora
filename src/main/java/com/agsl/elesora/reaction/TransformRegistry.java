package com.agsl.elesora.reaction;

public final class TransformRegistry {
    private static TransformRules rules = TransformRules.DEFAULT;

    private TransformRegistry() {
    }

    public static void set(TransformRules newRules) {
        rules = newRules;
    }

    public static TransformRules get() {
        return rules;
    }
}
