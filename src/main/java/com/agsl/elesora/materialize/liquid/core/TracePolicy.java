package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeMap;

public final class TracePolicy {
    private final double freezeMoles;
    private final double freezeFraction;
    private final double thawMoles;
    private final double thawFraction;

    public TracePolicy(double freezeMoles, double freezeFraction,
                       double thawMoles, double thawFraction) {
        if (!Double.isFinite(freezeMoles) || !Double.isFinite(freezeFraction)
                || !Double.isFinite(thawMoles) || !Double.isFinite(thawFraction)
                || freezeMoles < 0.0 || freezeFraction < 0.0
                || thawMoles < freezeMoles || thawFraction < freezeFraction) {
            throw new IllegalArgumentException("Invalid trace thresholds");
        }
        this.freezeMoles = freezeMoles;
        this.freezeFraction = freezeFraction;
        this.thawMoles = thawMoles;
        this.thawFraction = thawFraction;
    }

    public TracePolicy(FluidRules.Trace rules) {
        this(rules.freezeMoles(), rules.freezeFraction(), rules.thawMoles(), rules.thawFraction());
    }

    public static TracePolicy defaults() {
        return new TracePolicy(FluidRules.get().v1().trace());
    }

    public Set<CompositionData> update(Set<CompositionData> previousFrozen, FluidContent content) {
        if (content == null || content.empty()) {
            return Set.of();
        }
        double total = content.totalMoles();
        TreeMap<String, CompositionData> frozen = new TreeMap<>();
        for (var entry : content.amounts().entrySet()) {
            CompositionData species = entry.getKey();
            double amount = entry.getValue();
            double fraction = total <= 0.0 ? 0.0 : amount / total;
            boolean wasFrozen = previousFrozen != null && previousFrozen.contains(species);
            boolean shouldFreeze = wasFrozen
                    ? !(amount >= thawMoles && fraction >= thawFraction)
                    : amount < freezeMoles && fraction < freezeFraction;
            if (shouldFreeze) {
                frozen.put(species.displayOrderKey(), species);
            }
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(frozen.values()));
    }

    public boolean frozen(Set<CompositionData> frozen, CompositionData species) {
        return frozen != null && frozen.contains(species);
    }

    public double freezeMoles() {
        return freezeMoles;
    }

    public double freezeFraction() {
        return freezeFraction;
    }

    public double thawMoles() {
        return thawMoles;
    }

    public double thawFraction() {
        return thawFraction;
    }
}
