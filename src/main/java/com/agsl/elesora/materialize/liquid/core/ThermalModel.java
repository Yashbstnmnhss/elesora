package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ThermalModel {
    private ThermalModel() {
    }

    public static double capacity(ElementTable table, CompositionData species) {
        if (table == null || species == null || species.empty()) {
            return 0.0;
        }
        CompoundMetrics metrics = CompoundMetrics.of(table, species.counts());
        int atoms = 0;
        for (ElementCount count : species.counts()) {
            atoms += count.count();
        }
        double energy = atoms <= 0 ? 0.0 : metrics.energy() / atoms;
        HeatRules rules = HeatRules.Holder.get();
        double phase = rules.phaseSpecific().getOrDefault("liquid", 4.0);
        return metrics.mass() * phase * (1.0 + rules.energyScale() * energy);
    }

    public static double capacity(ElementTable table, FluidContent content) {
        if (table == null || content == null || content.empty()) {
            return 0.0;
        }
        double capacity = 0.0;
        for (Map.Entry<CompositionData, Double> entry : content.amounts().entrySet()) {
            capacity += entry.getValue() * capacity(table, entry.getKey());
        }
        return capacity;
    }

    public static double sensibleHeat(ElementTable table, FluidContent content) {
        return capacity(table, content) * (content == null ? 0.0 : content.temperature());
    }

    public static double mixTemperature(ElementTable table, FluidContent first, FluidContent second) {
        if (first == null || first.empty()) {
            return second == null ? HeatRules.Holder.get().standard() : second.temperature();
        }
        if (second == null || second.empty()) {
            return first.temperature();
        }
        double firstCapacity = capacity(table, first);
        double secondCapacity = capacity(table, second);
        double total = firstCapacity + secondCapacity;
        if (total <= 1.0e-9) {
            return HeatRules.Holder.get().clamp((first.temperature() + second.temperature()) / 2.0);
        }
        double mixed = (first.temperature() * firstCapacity + second.temperature() * secondCapacity) / total;
        return HeatRules.Holder.get().clamp(mixed);
    }

    public static FluidContent mix(ElementTable table, FluidContent first, FluidContent second) {
        if (first == null || first.empty()) {
            return second == null ? FluidContent.EMPTY : second;
        }
        if (second == null || second.empty()) {
            return first;
        }
        Map<CompositionData, Double> amounts = new LinkedHashMap<>(first.amounts());
        for (Map.Entry<CompositionData, Double> entry : second.amounts().entrySet()) {
            amounts.merge(entry.getKey(), entry.getValue(), Double::sum);
        }
        return new FluidContent(amounts, mixTemperature(table, first, second));
    }
}
