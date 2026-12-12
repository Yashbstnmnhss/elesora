package com.agsl.elesora.substance.compound;

import java.util.List;

public record Compound(
        String key,
        String formula,
        List<ElementCount> composition,
        MoleculeGraph graph,
        long structureHash,
        double polarity,
        double valence,
        double cohesion,
        double energy,
        double mass,
        double stability,
        double cellSize
) {
    public boolean crystalline() {
        return cellSize > 0.0;
    }
}
