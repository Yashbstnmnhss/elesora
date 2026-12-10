package com.agsl.elesora.binding;

import java.util.List;

import net.minecraft.resources.ResourceLocation;

public record Binding(
        ResourceLocation target,
        String family,
        String formula,
        double mass,
        double confidence,
        boolean opaque,
        List<String> projections
) {
    public static Binding opaque(ResourceLocation target, List<String> projections) {
        return new Binding(target, target.toString(), "", 0.0, 0.0, true, List.copyOf(projections));
    }

    public static Binding of(ResourceLocation target, String family, String formula, double mass,
                             List<String> projections) {
        return new Binding(target, family, formula, mass, 1.0, false, List.copyOf(projections));
    }
}
