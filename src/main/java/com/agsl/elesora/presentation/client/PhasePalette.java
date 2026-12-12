package com.agsl.elesora.presentation.client;

import com.agsl.elesora.thermo.Phase;

public final class PhasePalette {
    private PhasePalette() {
    }

    public static int color(Phase phase) {
        return PaletteHolder.get().phaseColor(phase);
    }
}
