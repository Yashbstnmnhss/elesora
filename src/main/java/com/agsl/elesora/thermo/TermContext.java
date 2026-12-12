package com.agsl.elesora.thermo;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;

public record TermContext(Compound compound, Phase phase, ThermoRules rules) {
    public int atomCount() {
        return compound.composition().stream().mapToInt(ElementCount::count).sum();
    }
}
