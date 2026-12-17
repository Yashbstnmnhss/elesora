package com.agsl.elesora.substance.compound.thermo;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.TagRegistry;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.PropertyCalculator;
import com.agsl.elesora.thermo.TermContext;
import com.agsl.elesora.thermo.TermRegistry;
import com.agsl.elesora.thermo.ThermoRules;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class CompoundThermoAdapter {
    private CompoundThermoAdapter() {
    }

    public static int atomCount(Compound compound) {
        return TermContext.sumCounts(compound.composition().stream().mapToInt(count -> count.count()));
    }

    public static double enthalpy(Compound compound, Phase phase, ThermoRules rules) {
        TermContext context = new TermContext(compound, phase, rules);
        return FreeEnergy.weightedSum(rules.enthalpyTerms(), id -> TermRegistry.evaluate(id, context));
    }

    public static double entropy(Compound compound, Phase phase, ThermoRules rules) {
        TermContext context = new TermContext(compound, phase, rules);
        return FreeEnergy.weightedSum(rules.entropyTerms(), id -> TermRegistry.evaluate(id, context));
    }

    public static Phase phase(Compound compound, double temperature, double pressure, ThermoRules rules) {
        return PhaseResolver.resolve(compound.cohesion(), compound.polarity(), compound.valence(),
                compound.mass(), compound.energy(), temperature, pressure, rules);
    }

    public static double meltingPoint(Compound compound, ThermoRules rules) {
        return PhaseResolver.meltingPoint(compound.cohesion(), compound.valence(), compound.polarity(), rules);
    }

    public static double boilingPoint(Compound compound, ThermoRules rules) {
        return PhaseResolver.boilingPoint(compound.cohesion(), compound.valence(), compound.mass(), rules);
    }

    public static double property(String property, Compound compound, ElementTable table,
                                  Phase phase, ThermoRules rules) {
        TermContext context = new TermContext(compound, phase, rules);
        double base = TermRegistry.evaluate(property, context);
        List<String> tags = TagRegistry.compoundTags(table, compound);
        double fromTags = TagRegistry.resolveEffects(tags).getOrDefault(property, 0.0);
        return PropertyCalculator.round100(base + fromTags);
    }

    public static Map<String, Double> all(Compound compound, ElementTable table,
                                          Phase phase, ThermoRules rules) {
        TermContext context = new TermContext(compound, phase, rules);
        Map<String, Double> result = new TreeMap<>();
        List<String> tags = TagRegistry.compoundTags(table, compound);
        Map<String, Double> effects = TagRegistry.resolveEffects(tags);
        for (String property : PropertyCalculator.PROPERTIES) {
            double value = TermRegistry.evaluate(property, context)
                    + effects.getOrDefault(property, 0.0);
            result.put(property, PropertyCalculator.round100(value));
        }
        return result;
    }
}
