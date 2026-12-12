package com.agsl.elesora.thermo;

import com.agsl.elesora.substance.compound.Compound;

public final class PhaseResolver {
    private PhaseResolver() {
    }

    public static Phase resolve(Compound compound, double temperature, double pressure, ThermoRules rules) {
        return resolve(compound.cohesion(), compound.polarity(), compound.valence(),
                compound.mass(), compound.energy(), temperature, pressure, rules);
    }

    public static Phase resolve(double cohesion, double polarity, double valence,
                                double mass, double energy,
                                double temperature, double pressure, ThermoRules rules) {
        double melting = rules.weight("melt_base")
                + cohesion * rules.weight("melt_cohesion")
                + valence * rules.weight("melt_valence")
                + polarity * rules.weight("melt_polarity");
        double boiling = rules.weight("boil_base")
                + cohesion * rules.weight("boil_cohesion")
                + valence * rules.weight("boil_valence")
                + mass * rules.weight("boil_mass")
                + (pressure - rules.standardPressure()) * rules.weight("boil_pressure");
        double plasma = rules.weight("plasma_base")
                + energy * rules.weight("plasma_energy");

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
        return meltingPoint(compound.cohesion(), compound.valence(), compound.polarity(), rules);
    }

    public static double meltingPoint(double cohesion, double valence, double polarity,
                                      ThermoRules rules) {
        return rules.weight("melt_base")
                + cohesion * rules.weight("melt_cohesion")
                + valence * rules.weight("melt_valence")
                + polarity * rules.weight("melt_polarity");
    }

    public static double boilingPoint(Compound compound, ThermoRules rules) {
        return boilingPoint(compound.cohesion(), compound.valence(), compound.mass(), rules);
    }

    public static double boilingPoint(double cohesion, double valence, double mass,
                                      ThermoRules rules) {
        return rules.weight("boil_base")
                + cohesion * rules.weight("boil_cohesion")
                + valence * rules.weight("boil_valence")
                + mass * rules.weight("boil_mass");
    }
}
