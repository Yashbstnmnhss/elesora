package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.Bundle;

import java.util.List;

import net.minecraft.resources.ResourceLocation;

import com.agsl.elesora.thermo.Phase;

public record Binding(
        ResourceLocation target,
        String family,
        Bundle composition,
        String formula,
        double mass,
        double confidence,
        boolean opaque,
        List<String> projections,
        Phase phase,
        double melting,
        double boiling
) {
    public static Binding opaque(ResourceLocation target, List<String> projections) {
        return new Binding(target, target.toString(), Bundle.EMPTY, "", 0.0, 0.0, true,
                List.copyOf(projections), null, 0.0, 0.0);
    }

    public static Binding of(ResourceLocation target, String family, Bundle composition,
                             String formula, double mass, List<String> projections) {
        return of(target, family, composition, formula, mass, projections, null, 0.0, 0.0);
    }

    public static Binding of(ResourceLocation target, String family, Bundle composition,
                             String formula, double mass, List<String> projections, Phase phase,
                             double melting, double boiling) {
        return new Binding(target, family, composition, formula, mass, 1.0, false,
                List.copyOf(projections), phase, melting, boiling);
    }

    public double fractionOf(String substance) {
        return composition.fractionOf(substance);
    }

    public boolean mixture() {
        return composition != null && !composition.single();
    }
}
