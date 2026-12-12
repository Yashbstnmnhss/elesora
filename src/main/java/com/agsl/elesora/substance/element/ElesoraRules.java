package com.agsl.elesora.substance.element;

public final class ElesoraRules {
    private static PeriodicLaw law = PeriodicLaw.DEFAULT;
    private static MarkovNames names = MarkovNames.DEFAULT;

    private ElesoraRules() {
    }

    public static PeriodicLaw law() {
        return law;
    }

    public static MarkovNames names() {
        return names;
    }

    public static void set(PeriodicLaw newLaw, MarkovNames newNames) {
        law = newLaw;
        names = newNames;
    }
}
