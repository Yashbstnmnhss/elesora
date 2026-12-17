package com.agsl.elesora.thermo;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.List;
import java.util.Map;

public final class PropertyCalculator {
    public static final List<String> PROPERTIES = List.of("hardness", "strength", "conductivity", "insulation",
            "catalysis", "poison", "antidote", "light", "volatility", "stability");

    private PropertyCalculator() {
    }

    public static double get(String property, Compound compound, ElementTable table,
                             Phase phase, ThermoRules rules) {
        return compound.property(property, table, phase, rules);
    }

    public static Map<String, Double> all(Compound compound, ElementTable table,
                                          Phase phase, ThermoRules rules) {
        return compound.properties(table, phase, rules);
    }

    public static double round100(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
