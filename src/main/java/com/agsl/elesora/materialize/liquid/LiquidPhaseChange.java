package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LiquidPhaseChange {
    private LiquidPhaseChange() {
    }

    public static int atoms(List<ElementCount> counts) {
        int total = 0;
        for (ElementCount entry : counts) {
            total += entry.count();
        }
        return total;
    }

    public static Materialized absorb(List<ElementCount> liquid, List<ElementCount> vapor,
                                      double pendingMoles, double absorbed) {
        double total = pendingMoles + absorbed;
        int units = (int) Math.floor(total);
        double remainder = total - units;
        if (units <= 0) {
            return new Materialized(liquid, remainder, 0);
        }
        Map<Integer, Integer> totals = new TreeMap<>();
        for (ElementCount entry : liquid) {
            totals.merge(entry.elementIndex(), entry.count(), Integer::sum);
        }
        for (ElementCount entry : vapor) {
            totals.merge(entry.elementIndex(), entry.count() * units, Integer::sum);
        }
        List<ElementCount> merged = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : totals.entrySet()) {
            merged.add(new ElementCount(entry.getKey(), entry.getValue()));
        }
        return new Materialized(List.copyOf(merged), remainder, units);
    }

    public static List<ElementCount> difference(List<ElementCount> before,
                                                List<ElementCount> after) {
        List<ElementCount> diff = new ArrayList<>();
        for (int index = 0; index < before.size(); index++) {
            ElementCount entry = before.get(index);
            int remaining = index < after.size() ? after.get(index).count() : 0;
            int removed = entry.count() - remaining;
            if (removed > 0) {
                diff.add(new ElementCount(entry.elementIndex(), entry.variantId(), removed));
            }
        }
        return List.copyOf(diff);
    }

    public static Result evaporate(ElementTable table, List<ElementCount> counts, double fraction) {
        if (table == null || counts == null || counts.isEmpty() || fraction <= 0.0) {
            return new Result(counts == null ? List.of() : counts, 0);
        }
        int volatileIndex = -1;
        double energy = -Double.MAX_VALUE;
        for (int index = 0; index < counts.size(); index++) {
            ElementCount entry = counts.get(index);
            if (entry.count() <= 0 || entry.elementIndex() < 0
                    || entry.elementIndex() >= table.elements().size()) {
                continue;
            }
            Element element = table.at(entry.elementIndex());
            if (element.energy() > energy) {
                energy = element.energy();
                volatileIndex = index;
            }
        }
        if (volatileIndex < 0) {
            return new Result(counts, 0);
        }
        ElementCount target = counts.get(volatileIndex);
        int removed = Math.max(1, (int) Math.round(target.count() * fraction));
        removed = Math.min(removed, target.count());
        if (target.count() - removed <= 0) {
            return new Result(counts, 0);
        }
        List<ElementCount> next = new ArrayList<>(counts.size());
        for (int index = 0; index < counts.size(); index++) {
            ElementCount entry = counts.get(index);
            next.add(index == volatileIndex
                    ? new ElementCount(entry.elementIndex(), entry.variantId(),
                    entry.count() - removed)
                    : entry);
        }
        return new Result(List.copyOf(next), removed);
    }

    public record Result(List<ElementCount> counts, int evaporated) {
    }

    public record Materialized(List<ElementCount> counts, double pending, int units) {
    }
}
