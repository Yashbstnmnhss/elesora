package com.agsl.elesora.materialize.gas.engine;

public record GasParcel(double moles, double volume, double ionizedMoles, double ionizationEnergy) {
    public GasParcel(double moles, double volume) {
        this(moles, volume, 0.0, 0.0);
    }

    public GasParcel scale(double factor) {
        return new GasParcel(moles * factor, volume * factor, ionizedMoles * factor, ionizationEnergy * factor);
    }

    public GasParcel merge(GasParcel other) {
        return new GasParcel(moles + other.moles, volume + other.volume,
                ionizedMoles + other.ionizedMoles, ionizationEnergy + other.ionizationEnergy);
    }
}
