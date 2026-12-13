package com.agsl.elesora.binding;

public record FormulaBias(int elementsMax, double hetero,
                          double chain, double ring) {
    public static final FormulaBias NONE = new FormulaBias(0, 0.0, 0.0, 0.0);

    public static FormulaBias of(ClassSpec spec) {
        if (spec == null) {
            return NONE;
        }
        return new FormulaBias(spec.elementsMax(), spec.heteroBias(),
                spec.chainBias(), spec.ringBias());
    }

    public boolean active() {
        return elementsMax > 0 || hetero != 0.0 || chain != 0.0 || ring != 0.0;
    }
}
