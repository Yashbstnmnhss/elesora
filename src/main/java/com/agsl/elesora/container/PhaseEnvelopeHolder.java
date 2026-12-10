package com.agsl.elesora.container;

public final class PhaseEnvelopeHolder {
    private static volatile PhaseEnvelope envelope = PhaseEnvelope.DEFAULT;

    private PhaseEnvelopeHolder() {
    }

    public static PhaseEnvelope get() {
        return envelope;
    }

    public static void set(PhaseEnvelope value) {
        envelope = value == null ? PhaseEnvelope.DEFAULT : value;
    }
}
