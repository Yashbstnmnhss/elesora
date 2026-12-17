package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.element.ElementTable;

import java.util.LinkedHashMap;

record LiquidTransfer(ContentCell source, ContentCell target) {
    static LiquidTransfer plan(ElementTable table, ContentCell source, ContentCell target,
                               double requested, double capacity) {
        double volume = PortionMath.portion(source.volume(), requested,
                Math.min(capacity, LiquidVolume.FULL) - target.volume());
        if (source.empty() || !Double.isFinite(requested) || !Double.isFinite(volume) || volume <= 0.0
                || !matches(source.volume() - (source.volume() - volume), volume)
                || !matches(target.volume() + volume - target.volume(), volume)) {
            return null;
        }
        var split = SubstanceLiquidBlockEntity.split(source, volume);
        var moved = split.portion();
        if (moved.moles().size() != source.moles().size()
                || !LiquidPhaseChange.debited(source, split.remaining(), moved.moles())) {
            return null;
        }
        ContentCell credited = credit(table, target, moved);
        return credited == null ? null : new LiquidTransfer(split.remaining(), credited);
    }

    static ContentCell credit(ElementTable table, ContentCell target, ContentCell moved) {
        double volume = Math.min(LiquidVolume.FULL, target.volume() + moved.volume());
        if (!matches(volume - target.volume(), moved.volume())) {
            return null;
        }
        var merged = new LinkedHashMap<>(target.moles());
        for (var entry : moved.moles().entrySet()) {
            double previous = target.moles().getOrDefault(entry.getKey(), 0.0);
            double next = previous + entry.getValue();
            if (!matches(next - previous, entry.getValue())) {
                return null;
            }
            merged.put(entry.getKey(), next);
        }
        double temperature = target.empty() ? moved.temperature()
                : HeatCapacity.mix(target.temperature(), HeatCapacity.of(table, target),
                        moved.temperature(), HeatCapacity.of(table, moved));
        return new ContentCell(volume, merged, temperature);
    }

    private static boolean matches(double delta, double expected) {
        return Double.isFinite(delta) && Math.abs(delta - expected) <= expected * 1.0e-9;
    }
}
