package com.agsl.elesora.substance.compound;

import com.agsl.elesora.substance.compound.thermo.CompoundThermoAdapter;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.ThermoRules;

import java.util.List;
import java.util.Map;

public record Compound(
        String key,
        String formula,
        List<ElementCount> composition,
        MoleculeGraph graph,
        long structureHash,
        double polarity,
        double valence,
        double cohesion,
        double energy,
        double mass,
        double stability,
        double cellSize
) {
    public boolean crystalline() {
        return cellSize > 0.0;
    }

    public int atomCount() {
        return CompoundThermoAdapter.atomCount(this);
    }

    public double enthalpy(Phase phase, ThermoRules rules) {
        return CompoundThermoAdapter.enthalpy(this, phase, rules);
    }

    public double entropy(Phase phase, ThermoRules rules) {
        return CompoundThermoAdapter.entropy(this, phase, rules);
    }

    public Phase phase(double temperature, double pressure, ThermoRules rules) {
        return CompoundThermoAdapter.phase(this, temperature, pressure, rules);
    }

    public double meltingPoint(ThermoRules rules) {
        return CompoundThermoAdapter.meltingPoint(this, rules);
    }

    public double boilingPoint(ThermoRules rules) {
        return CompoundThermoAdapter.boilingPoint(this, rules);
    }

    public double property(String property, ElementTable table, Phase phase, ThermoRules rules) {
        return CompoundThermoAdapter.property(property, this, table, phase, rules);
    }

    public Map<String, Double> properties(ElementTable table, Phase phase, ThermoRules rules) {
        return CompoundThermoAdapter.all(this, table, phase, rules);
    }
}
