package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.element.ElementTable;

public final class HeatConduction {
    public record Pair(ContentCell first, ContentCell second) {
    }

    private HeatConduction() {
    }

    public static Pair exchange(ElementTable table, ContentCell first, ContentCell second,
                                double rate) {
        double firstCapacity = HeatCapacity.of(table, first);
        double secondCapacity = HeatCapacity.of(table, second);
        if (firstCapacity <= 1.0e-9 || secondCapacity <= 1.0e-9) {
            return new Pair(first, second);
        }
        double share = Math.max(0.0, Math.min(1.0, rate));
        double delta = (second.temperature() - first.temperature()) * share;
        double firstShare = secondCapacity / (firstCapacity + secondCapacity);
        double secondShare = firstCapacity / (firstCapacity + secondCapacity);
        return new Pair(
                first.withTemperature(first.temperature() + delta * firstShare),
                second.withTemperature(second.temperature() - delta * secondShare));
    }
}
