package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;

import java.util.LinkedHashMap;
import java.util.Map;

public final class PortionMath {
    private PortionMath() {
    }

    public static double portion(double quantity, double request, double capacity) {
        return Math.min(quantity, Math.min(request, capacity));
    }

    public static double ratio(double taken, double quantity) {
        return taken / quantity;
    }

    public static Map<CompositionData, Double> portionMoles(Map<CompositionData, Double> moles,
                                                             double ratio) {
        Map<CompositionData, Double> portion = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            double value = entry.getValue() * ratio;
            if (value > 0.0) {
                portion.put(entry.getKey(), value);
            }
        }
        return portion;
    }

    public static Map<CompositionData, Double> residualMoles(Map<CompositionData, Double> moles,
                                                              Map<CompositionData, Double> portion) {
        Map<CompositionData, Double> remaining = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            double value = entry.getValue() - portion.getOrDefault(entry.getKey(), 0.0);
            if (value > 0.0) {
                remaining.put(entry.getKey(), value);
            }
        }
        return remaining;
    }
}
