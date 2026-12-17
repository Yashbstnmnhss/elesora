package com.agsl.elesora.thermo;

import com.agsl.elesora.substance.compound.Compound;

import java.util.stream.IntStream;

public record TermContext(Compound compound, Phase phase, ThermoRules rules) {
    public int atomCount() {
        return compound.atomCount();
    }

    public static int sumCounts(IntStream counts) {
        return counts.sum();
    }
}
