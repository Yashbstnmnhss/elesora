package com.agsl.elesora.container;

public record PhaseEnvelope(double minTemperature, double maxTemperature) {
    public static final PhaseEnvelope DEFAULT = new PhaseEnvelope(260.0, 360.0);
}
