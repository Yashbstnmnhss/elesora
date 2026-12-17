package com.agsl.elesora.materialize.liquid;

public final class LatentHeat {
    private LatentHeat() {
    }

    public static double energy(double atomMoles) {
        return Math.max(0.0, atomMoles) * FluidRules.get().phase().latentScale();
    }

    public static double delta(double atomMoles, double capacity) {
        return capacity > 0.0 ? energy(atomMoles) / capacity : 0.0;
    }
}
