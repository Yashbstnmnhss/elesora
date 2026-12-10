package com.agsl.elesora.binding;

import java.util.List;

public final class NicheHolder {
    private static volatile List<NicheSpec> niches = List.of();

    private NicheHolder() {
    }

    public static List<NicheSpec> get() {
        return niches;
    }

    public static void set(List<NicheSpec> value) {
        niches = value == null ? List.of() : List.copyOf(value);
    }
}
