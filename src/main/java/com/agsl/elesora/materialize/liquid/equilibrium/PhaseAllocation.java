package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

public record PhaseAllocation(Map<CompositionData, Double> amounts, double moles,
                              double volume, double density) {
    public PhaseAllocation {
        Map<String, CompositionData> sorted = new TreeMap<>();
        if (amounts != null) {
            for (Map.Entry<CompositionData, Double> entry : amounts.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().empty()
                        && entry.getValue() != null && entry.getValue() > 0.0) {
                    sorted.put(entry.getKey().displayOrderKey(), entry.getKey());
                }
            }
        }
        Map<CompositionData, Double> ordered = new LinkedHashMap<>();
        for (CompositionData species : sorted.values()) {
            ordered.put(species, amounts.get(species));
        }
        amounts = Collections.unmodifiableMap(ordered);
        moles = Math.max(0.0, moles);
        volume = Math.max(0.0, volume);
        density = Math.max(0.0, density);
    }

    public String signature() {
        return String.join(",", amounts.keySet().stream()
                .map(CompositionData::canonicalKey).toList());
    }
}
