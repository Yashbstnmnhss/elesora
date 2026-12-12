package com.agsl.elesora.substance.compound;

import java.util.List;

public final class CompoundHolder {
    private static List<Compound> compounds = List.of();

    private CompoundHolder() {
    }

    public static List<Compound> get() {
        return compounds;
    }

    public static void set(List<Compound> newCompounds) {
        compounds = List.copyOf(newCompounds);
    }
}
