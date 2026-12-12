package com.agsl.elesora.reaction;

import java.util.List;

import com.agsl.elesora.substance.compound.ElementCount;

public record ReactionChannel(
        String kind,
        List<StoichEntry> reactants,
        List<StoichEntry> products,
        List<ElementCount> reactantAtoms,
        List<ElementCount> productAtoms,
        List<ElementaryStep> steps,
        double deltaG,
        double activationEnergy,
        double rate,
        double equilibrium,
        boolean spontaneous,
        List<String> observables
) {
    public double rateDeterminingEnergy() {
        double max = 0.0;
        for (ElementaryStep step : steps) {
            max = Math.max(max, step.activationEnergy());
        }
        return max;
    }
}
