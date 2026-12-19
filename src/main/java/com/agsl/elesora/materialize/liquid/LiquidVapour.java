package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;

import java.util.List;

public final class LiquidVapour {
    private LiquidVapour() {
    }

    public static double saturationPressure(ElementTable table, String formula, double temperature) {
        if (table == null || formula == null || formula.isEmpty()) {
            return 0.0;
        }
        List<ElementCount> counts;
        try {
            counts = GasFormula.parse(table, formula);
        } catch (IllegalArgumentException error) {
            return 0.0;
        }
        Compound compound = CompoundGenerator.create(table, counts);
        return compound == null ? 0.0 : saturationPressure(compound, temperature);
    }

    public static double saturationPressure(Compound compound, double temperature) {
        ThermoRules rules = ThermoHolder.get();
        double boiling = Math.max(1.0, PhaseResolver.boilingPoint(compound, rules));
        double latent = Math.max(1.0, compound.energy()
                * FluidRules.get().phase().latentScale());
        double gasConstant = Math.max(1.0e-6, rules.gasConstant());
        double exponent = -latent / gasConstant
                * (1.0 / Math.max(1.0, temperature) - 1.0 / boiling);
        exponent = Math.max(-8.0, Math.min(8.0, exponent));
        return rules.standardPressure() * Math.exp(exponent);
    }

    public static double condensationMoles(double partialPressure, double saturationPressure,
                                           double baseMoles) {
        if (saturationPressure <= 0.0) {
            return 0.0;
        }
        double supersaturation = (partialPressure - saturationPressure) / saturationPressure;
        double factor = Math.max(0.0, Math.min(2.0, supersaturation));
        return baseMoles * factor;
    }
}
