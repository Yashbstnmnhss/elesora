package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.List;

public final class LatentHeat {
    private LatentHeat() {
    }

    public static double energy(int atoms) {
        return Math.max(0, atoms) * FluidRules.get().phase().latentScale();
    }

    public static double drop(ElementTable table, List<ElementCount> remaining,
                              int evaporatedAtoms) {
        double capacity = HeatCapacity.of(table, remaining);
        if (capacity <= 1.0e-9) {
            return 0.0;
        }
        return energy(evaporatedAtoms) / capacity;
    }

    public static double rise(ElementTable table, List<ElementCount> merged,
                              int condensedAtoms) {
        double capacity = HeatCapacity.of(table, merged);
        if (capacity <= 1.0e-9) {
            return 0.0;
        }
        return energy(condensedAtoms) / capacity;
    }
}
