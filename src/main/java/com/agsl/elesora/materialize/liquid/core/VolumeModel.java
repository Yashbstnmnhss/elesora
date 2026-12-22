package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.Map;

public final class VolumeModel {
    private VolumeModel() {
    }

    public static double molarVolume(ElementTable table, CompositionData species) {
        if (table == null || species == null || species.empty()) {
            return 0.0;
        }
        double density = LiquidProperties.of(table, species.counts()).density();
        double mass = CompoundMetrics.of(table, species.counts()).mass();
        return density > 0.0 && mass > 0.0 ? mass / density : 0.0;
    }

    public static double volume(ElementTable table, FluidContent content) {
        if (table == null || content == null || content.empty()) {
            return 0.0;
        }
        return volume(table, content.amounts());
    }

    public static double volume(ElementTable table, Map<CompositionData, Double> amounts) {
        if (table == null || amounts == null || amounts.isEmpty()) {
            return 0.0;
        }
        double volume = 0.0;
        for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
            double amount = entry.getValue();
            if (!Double.isFinite(amount) || amount <= 0.0) {
                continue;
            }
            volume += amount * molarVolume(table, entry.getKey());
        }
        return volume;
    }
}
