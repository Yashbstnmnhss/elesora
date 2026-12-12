package com.agsl.elesora.container;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class SolventModel {
    private static final double MIN_ACTIVITY = 0.02;

    private final Compound solvent;
    private final double melting;
    private final double boiling;

    private SolventModel(Compound solvent, double melting, double boiling) {
        this.solvent = solvent;
        this.melting = melting;
        this.boiling = boiling;
    }

    public static SolventModel of(ElementTable table) {
        ThermoRules rules = ThermoHolder.get();
        Compound best = null;
        double bestMelting = Double.MAX_VALUE;
        for (Element element : table.elements()) {
            if (element.valence() <= 0) {
                continue;
            }
            Compound candidate = CompoundGenerator.simpleSubstance(table, element);
            double melting = PhaseResolver.meltingPoint(candidate, rules);
            boolean liquid = PhaseResolver.resolve(candidate, rules.standardTemperature(),
                    rules.standardPressure(), rules) == Phase.LIQUID;
            if (liquid && melting < bestMelting) {
                bestMelting = melting;
                best = candidate;
            }
        }
        if (best == null) {
            for (Element element : table.elements()) {
                Compound candidate = CompoundGenerator.simpleSubstance(table, element);
                double melting = PhaseResolver.meltingPoint(candidate, rules);
                if (melting < bestMelting) {
                    bestMelting = melting;
                    best = candidate;
                }
            }
        }
        if (best == null) {
            best = CompoundGenerator.simpleSubstance(table, table.elements().get(0));
        }
        return new SolventModel(best,
                PhaseResolver.meltingPoint(best, rules),
                PhaseResolver.boilingPoint(best, rules));
    }

    public Compound solvent() {
        return solvent;
    }

    public double meltingPoint() {
        return melting;
    }

    public double boilingPoint() {
        return boiling;
    }

    public boolean liquidAt(double temperature) {
        return temperature >= melting;
    }

    public double activity(double temperature) {
        if (temperature < melting) {
            return MIN_ACTIVITY;
        }
        double span = Math.max(1.0, boiling - melting);
        double ratio = (temperature - melting) / span;
        return round(Math.max(MIN_ACTIVITY, Math.min(1.0, Math.pow(ratio, 0.6))));
    }

    public static double humidity(double activity, double localSolventFraction, boolean precipitating) {
        double base = activity * (0.25 + 0.75 * clamp(localSolventFraction));
        if (precipitating) {
            base += 0.25;
        }
        return round(clamp(base));
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
