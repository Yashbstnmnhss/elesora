package com.agsl.elesora.materialize.gas.engine;

public record GasParcel(double moles, double volume) {
    public GasParcel scale(double factor) {
        return new GasParcel(moles * factor, volume * factor);
    }

    public GasParcel merge(GasParcel other) {
        return new GasParcel(moles + other.moles, volume + other.volume);
    }
}
