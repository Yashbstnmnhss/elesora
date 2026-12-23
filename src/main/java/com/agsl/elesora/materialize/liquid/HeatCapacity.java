package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.List;
import java.util.Map;

public final class HeatCapacity {
    private HeatCapacity() {
    }

    public static double of(ElementTable table, CompositionData species) {
        return species == null ? 0.0 : of(table, species.counts(), "liquid");
    }

    public static double of(ElementTable table, List<ElementCount> composition) {
        return of(table, composition, "liquid");
    }

    public static double of(ElementTable table, List<ElementCount> composition,
                            String phaseName) {
        if (table == null || composition == null || composition.isEmpty()) {
            return 0.0;
        }
        CompoundMetrics metrics = CompoundMetrics.of(table, composition);
        int atoms = 0;
        for (ElementCount count : composition) {
            atoms += count.count();
        }
        double energy = atoms <= 0 ? 0.0 : metrics.energy() / atoms;
        HeatRules rules = HeatRules.Holder.get();
        double phase = rules.phaseSpecific().getOrDefault(phaseName, 4.0);
        return metrics.mass() * phase * (1.0 + rules.energyScale() * energy);
    }

    public static double of(ElementTable table, ContentCell cell) {
        if (table == null || cell == null || cell.empty()) {
            return 0.0;
        }
        double capacity = 0.0;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            capacity += entry.getValue() * of(table, entry.getKey());
        }
        return capacity;
    }

    public static double of(ElementTable table, FluidContent content) {
        if (table == null || content == null || content.empty()) {
            return 0.0;
        }
        double capacity = 0.0;
        for (Map.Entry<CompositionData, Double> entry : content.amounts().entrySet()) {
            capacity += entry.getValue() * of(table, entry.getKey());
        }
        return capacity;
    }

    public static double mix(double firstTemperature, double firstCapacity,
                             double secondTemperature, double secondCapacity) {
        double total = firstCapacity + secondCapacity;
        if (total <= 1.0e-9) {
            return HeatRules.Holder.get().clamp((firstTemperature + secondTemperature) / 2.0);
        }
        return HeatRules.Holder.get().clamp(
                (firstTemperature * firstCapacity + secondTemperature * secondCapacity) / total);
    }

    public static double relax(double temperature, double ambient, double rate) {
        double next = temperature + (ambient - temperature) * Math.max(0.0, Math.min(1.0, rate));
        return HeatRules.Holder.get().clamp(next);
    }
}
