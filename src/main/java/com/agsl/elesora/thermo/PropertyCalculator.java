package com.agsl.elesora.thermo;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.TagRegistry;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class PropertyCalculator {
    private PropertyCalculator() {
    }

    public static double get(String property, Compound compound, ElementTable table,
                             Phase phase, ThermoRules rules) {
        TermContext context = new TermContext(compound, phase, rules);
        double base = TermRegistry.evaluate(property, context);
        List<String> tags = TagRegistry.compoundTags(table, compound);
        double fromTags = TagRegistry.resolveEffects(tags).getOrDefault(property, 0.0);
        return Math.round((base + fromTags) * 100.0) / 100.0;
    }

    public static Map<String, Double> all(Compound compound, ElementTable table,
                                          Phase phase, ThermoRules rules) {
        TermContext context = new TermContext(compound, phase, rules);
        Map<String, Double> result = new TreeMap<>();
        List<String> tags = TagRegistry.compoundTags(table, compound);
        Map<String, Double> effects = TagRegistry.resolveEffects(tags);
        for (String property : List.of("hardness", "strength", "conductivity", "insulation",
                "catalysis", "poison", "antidote", "light", "volatility", "stability")) {
            double value = TermRegistry.evaluate(property, context)
                    + effects.getOrDefault(property, 0.0);
            result.put(property, Math.round(value * 100.0) / 100.0);
        }
        return result;
    }
}
