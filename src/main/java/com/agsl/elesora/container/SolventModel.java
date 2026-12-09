package com.agsl.elesora.container;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.CompoundLibrary;
import com.agsl.elesora.compound.ElementCount;
import com.agsl.elesora.element.Element;
import com.agsl.elesora.element.ElementTable;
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
        Element donor = table.elements().stream()
                .filter(element -> element.valence() == 1)
                .min(Comparator.comparingDouble(Element::cohesion).thenComparingInt(Element::index))
                .orElse(table.elements().get(0));
        Element acceptor = table.elements().stream()
                .filter(element -> element.valence() == 2)
                .max(Comparator.comparingDouble(Element::affinity).thenComparingInt(Element::index))
                .orElse(table.elements().get(table.elements().size() - 1));
        if (donor.index() == acceptor.index()) {
            acceptor = table.elements().stream()
                    .filter(element -> element.valence() >= 2 && element.index() != donor.index())
                    .max(Comparator.comparingDouble(Element::affinity))
                    .orElse(acceptor);
        }

        List<ElementCount> composition = new ArrayList<>();
        composition.add(new ElementCount(donor.index(), 2));
        composition.add(new ElementCount(acceptor.index(), 1));
        Compound solvent = CompoundLibrary.get(table, composition);
        return new SolventModel(solvent,
                PhaseResolver.meltingPoint(solvent, rules),
                PhaseResolver.boilingPoint(solvent, rules));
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
