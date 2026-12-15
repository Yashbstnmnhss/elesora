package com.agsl.elesora.materialize.form;

public final class FormElectrical {
    private FormElectrical() {
    }

    public static boolean conductive(FormProperties properties) {
        return FormCapabilities.of(properties).contains(FormCapabilities.CONDUCTIVE);
    }

    public static int transmit(FormProperties properties, int inputSignal) {
        if (properties == null || inputSignal <= 0 || !conductive(properties)) {
            return 0;
        }
        double conductivity = Math.max(0.0, Math.min(1.0, properties.conductivity()));
        double max = FormCapabilitiesRules.Holder.get().electrical().maxAttenuation();
        int attenuation = Math.max(1, (int) Math.floor((1.0 - conductivity) * max));
        return Math.max(0, inputSignal - attenuation);
    }
}
