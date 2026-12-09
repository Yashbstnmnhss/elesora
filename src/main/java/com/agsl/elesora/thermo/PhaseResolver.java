package com.agsl.elesora.thermo;

import com.agsl.elesora.compound.Compound;

public final class PhaseResolver {
    private PhaseResolver() {
    }

    public static Phase resolve(Compound compound, double temperature, double pressure, ThermoRules rules) {
        double melting = rules.weight("melt_base")
                + compound.cohesion() * rules.weight("melt_cohesion")
                + compound.polarity() * rules.weight("melt_polarity");
        double boiling = rules.weight("boil_base")
                + compound.cohesion() * rules.weight("boil_cohesion")
                + compound.mass() * rules.weight("boil_mass")
                + (pressure - rules.standardPressure()) * rules.weight("boil_pressure");
        double plasma = rules.weight("plasma_base")
                + compound.energy() * rules.weight("plasma_energy");

        if (temperature >= plasma) {
            return Phase.PLASMA;
        }
        if (temperature >= boiling) {
            return Phase.GAS;
        }
        if (temperature >= melting) {
            return Phase.LIQUID;
        }
        return Phase.SOLID;
    }

    public static double meltingPoint(Compound compound, ThermoRules rules) {
        return rules.weight("melt_base")
                + compound.cohesion() * rules.weight("melt_cohesion")
                + compound.polarity() * rules.weight("melt_polarity");
    }

    public static double boilingPoint(Compound compound, ThermoRules rules) {
        return rules.weight("boil_base")
                + compound.cohesion() * rules.weight("boil_cohesion")
                + compound.mass() * rules.weight("boil_mass");
    }
}
