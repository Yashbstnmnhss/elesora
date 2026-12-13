package com.agsl.elesora.binding;

import com.agsl.elesora.thermo.Phase;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class SubstancePhase {
    private static final Map<String, Phase> PHASES = new ConcurrentHashMap<>();

    private SubstancePhase() {
    }

    public static void put(String substance, Phase phase) {
        if (substance != null && phase != null) {
            PHASES.putIfAbsent(substance, phase);
        }
    }

    public static Phase get(String substance) {
        return PHASES.get(substance);
    }

    public static void clear() {
        PHASES.clear();
    }
}
