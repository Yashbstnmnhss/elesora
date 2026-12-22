package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.InventoryTransfer;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

record LiquidTransfer(ContentCell source, ContentCell target) {
    static LiquidTransfer planContact(ElementTable table, ContentCell source, double requested,
                                      List<Double> contact) {
        if (table == null || source.empty() || !Double.isFinite(requested) || requested <= 0.0) {
            return null;
        }
        var phases = PhaseDistribution.of(table, source).phases();
        if (phases.size() != contact.size()) {
            return null;
        }
        double[] remaining = new double[phases.size()];
        double[] taken = new double[phases.size()];
        for (int i = 0; i < phases.size(); i++) {
            double area = contact.get(i);
            if (!Double.isFinite(area) || area < 0.0) {
                return null;
            }
            remaining[i] = area > 0.0 ? phases.get(i).volume() : 0.0;
        }
        double left = Math.min(source.volume(), requested);
        for (int round = 0; round <= phases.size() && left > 0.0; round++) {
            double weight = 0.0;
            for (int i = 0; i < phases.size(); i++) {
                if (remaining[i] > 0.0) {
                    weight += contact.get(i);
                }
            }
            if (!(weight > 0.0)) {
                break;
            }
            double allocated = 0.0;
            for (int i = 0; i < phases.size(); i++) {
                double share = Math.min(remaining[i], left * contact.get(i) / weight);
                remaining[i] -= share;
                taken[i] += share;
                allocated += share;
            }
            if (!(allocated > 0.0)) {
                break;
            }
            left -= allocated;
        }
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        double volume = 0.0;
        for (int i = 0; i < phases.size(); i++) {
            var phase = phases.get(i);
            if (!(taken[i] > 0.0) || !(phase.volume() > 0.0)) {
                continue;
            }
            double fraction = taken[i] / phase.volume();
            phase.amounts().forEach((species, amount) -> amounts.merge(species, amount * fraction, Double::sum));
            volume += taken[i];
        }
        if (!(volume > 0.0) || amounts.isEmpty()) {
            return null;
        }
        ContentCell rest = source.removeFraction(amounts, volume);
        if (!LiquidPhaseChange.debited(source, rest, amounts)
                || !matches(source.volume() - rest.volume(), volume)) {
            return null;
        }
        return new LiquidTransfer(rest, new ContentCell(volume, amounts, source.temperature()));
    }

    static LiquidTransfer planDownward(ElementTable table, ContentCell source, double requested) {
        if (table == null || source.empty() || !Double.isFinite(requested) || requested <= 0.0) {
            return null;
        }
        if (requested >= source.volume()) {
            return new LiquidTransfer(ContentCell.EMPTY, source);
        }
        double wanted = requested;
        double remaining = wanted;
        Map<CompositionData, Double> amounts = new LinkedHashMap<>();
        for (var phase : PhaseDistribution.of(table, source).phases()) {
            if (!(phase.volume() > 0.0) || !(remaining > 0.0)) {
                continue;
            }
            double taken = Math.min(remaining, phase.volume());
            double ratio = taken / phase.volume();
            phase.amounts().forEach((species, amount) -> amounts.merge(species, amount * ratio, Double::sum));
            remaining -= taken;
        }
        double movedVolume = wanted - remaining;
        if (!(movedVolume > 0.0) || amounts.isEmpty()) {
            return null;
        }
        ContentCell left = source.removeFraction(amounts, movedVolume);
        if (!LiquidPhaseChange.debited(source, left, amounts)
                || !matches(source.volume() - left.volume(), movedVolume)) {
            return null;
        }
        ContentCell moved = new ContentCell(movedVolume, amounts, source.temperature());
        return new LiquidTransfer(left, moved);
    }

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
                || !LiquidPhaseChange.debited(source, split.remaining(), moved.moles())
                || InventoryTransfer.plan(identities(source.moles()), identities(target.moles()),
                identities(moved.moles())).isEmpty()) {
            return null;
        }
        ContentCell credited = credit(table, target, moved);
        return credited == null ? null : new LiquidTransfer(split.remaining(), credited);
    }

    private static Map<SpeciesIdentity, Double> identities(Map<CompositionData, Double> amounts) {
        Map<SpeciesIdentity, Double> result = new LinkedHashMap<>();
        amounts.forEach((species, amount) -> result.merge(species.identity(), amount, Double::sum));
        return result;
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
