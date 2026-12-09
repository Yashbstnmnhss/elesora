package com.agsl.elesora.reaction;

import java.util.List;

public record ReactionChannel(
        String templateId,
        List<StoichEntry> reactants,
        List<StoichEntry> products,
        double deltaG,
        double activationEnergy,
        double rate,
        double equilibrium,
        boolean spontaneous,
        List<String> observables
) {
}
