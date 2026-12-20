package com.agsl.elesora.presentation.text;

import com.agsl.elesora.binding.FinishAssembly;

import java.util.List;

public final class SubstanceParts {
    private SubstanceParts() {
    }

    public static List<String> of(FinishAssembly finish, List<String> fallback) {
        if (finish != null) {
            return List.of("base " + finish.base().formula(), "finish " + finish.finish().formula());
        }
        return fallback == null ? List.of() : List.copyOf(fallback);
    }
}
