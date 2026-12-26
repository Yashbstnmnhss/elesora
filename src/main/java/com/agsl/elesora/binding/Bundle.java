package com.agsl.elesora.binding;

import com.agsl.elesora.binding.trait.TraitMath;
import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.trait.TraitSet;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

public record Bundle(Map<String, Double> fractions) {
    public static final Bundle EMPTY = new Bundle(Map.of());

    public static Bundle of(String substance, double fraction) {
        return new Bundle(Collections.singletonMap(substance, fraction));
    }

    public static Bundle normalize(Map<String, Double> raw) {
        double total = 0.0;
        for (double value : raw.values()) {
            if (value > 0.0) {
                total += value;
            }
        }
        if (total <= 0.0) {
            return EMPTY;
        }
        Map<String, Double> sorted = new TreeMap<>();
        for (Map.Entry<String, Double> entry : raw.entrySet()) {
            if (entry.getValue() > 0.0) {
                sorted.put(entry.getKey(), entry.getValue() / total);
            }
        }
        return new Bundle(Collections.unmodifiableMap(new LinkedHashMap<>(sorted)));
    }

    public Bundle merge(Bundle other, double weight) {
        if (other == null || other.fractions().isEmpty() || weight <= 0.0) {
            return this;
        }
        Map<String, Double> combined = new LinkedHashMap<>(fractions);
        for (Map.Entry<String, Double> entry : other.fractions().entrySet()) {
            combined.merge(entry.getKey(), entry.getValue() * weight, Double::sum);
        }
        return normalize(combined);
    }

    public Bundle scaled(String substance, double fraction) {
        Map<String, Double> combined = new LinkedHashMap<>(fractions);
        combined.merge(substance, fraction, Double::sum);
        return normalize(combined);
    }

    public double fractionOf(String substance) {
        return fractions.getOrDefault(substance, 0.0);
    }

    public double mass(Map<String, Double> unitMass) {
        double total = 0.0;
        for (Map.Entry<String, Double> entry : fractions.entrySet()) {
            total += entry.getValue() * unitMass.getOrDefault(entry.getKey(), 0.0);
        }
        return total;
    }

    public TraitMath.Result mixTraits(TraitRuleSpec.WeightBasis fractionBasis,
                                      Function<String, TraitSet> resolve,
                                      Map<ResourceLocation, TraitRuleSpec> rules) {
        var inputs = new ArrayList<TraitMath.Component>();
        for (var entry : new TreeMap<>(fractions).entrySet()) {
            double amount = entry.getValue();
            if (!Double.isFinite(amount) || amount < 0.0) {
                throw new IllegalArgumentException("Invalid mixture fraction");
            }
            if (amount == 0.0) {
                continue;
            }
            var traits = resolve.apply(entry.getKey());
            var amounts = fractionBasis == TraitRuleSpec.WeightBasis.NONE
                    ? Map.<TraitRuleSpec.WeightBasis, Double>of() : Map.of(fractionBasis, amount);
            inputs.add(new TraitMath.Component(traits == null ? TraitSet.EMPTY : traits, amounts));
        }
        return TraitMath.mixByBasis(inputs, rules);
    }

    public boolean single() {
        return fractions.size() == 1;
    }

    public String dominant() {
        String best = "";
        double value = -1.0;
        for (Map.Entry<String, Double> entry : fractions.entrySet()) {
            if (entry.getValue() > value) {
                value = entry.getValue();
                best = entry.getKey();
            }
        }
        return best;
    }
}
