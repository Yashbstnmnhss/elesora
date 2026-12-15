package com.agsl.elesora.materialize.form;

import java.util.LinkedHashSet;
import java.util.Set;

public final class FormCapabilities {
    public static final String CONDUCTIVE = "conductive";
    public static final String EXPLOSIVE = "explosive";
    public static final String FLAMMABLE = "flammable";
    public static final String THERMAL_CONDUCTOR = "thermal_conductor";
    public static final String STRUCTURAL = "structural";

    private FormCapabilities() {
    }

    public static Set<String> of(FormProperties properties) {
        return of(properties, FormCapabilitiesRules.Holder.get());
    }

    public static Set<String> of(FormProperties properties, FormCapabilitiesRules rules) {
        Set<String> result = new LinkedHashSet<>();
        if (properties == null || rules == null) {
            return result;
        }
        for (var entry : rules.capabilities().entrySet()) {
            FormCapabilitiesRules.Capability capability = entry.getValue();
            if (properties.conductivity() >= capability.minConductivity()
                    && properties.energy() >= capability.minEnergy()
                    && properties.flammability() >= capability.minFlammability()
                    && properties.hardness() >= capability.minHardness()
                    && properties.thermalConductivity() >= capability.minThermalConductivity()
                    && properties.stability() >= capability.minStability()
                    && properties.porosity() <= capability.maxPorosity()) {
                result.add(entry.getKey());
            }
        }
        return result;
    }
}
