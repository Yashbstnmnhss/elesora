package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LiquidEquilibriumCache {
    private final int maxEntries;
    private final LinkedHashMap<Key, LiquidEquilibrium.Result> entries;
    private long hits;
    private long misses;
    private long evictions;

    public LiquidEquilibriumCache(int maxEntries) {
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("Equilibrium cache requires positive capacity");
        }
        this.maxEntries = maxEntries;
        this.entries = new LinkedHashMap<>(16, 0.75F, true);
    }

    public record Stats(long hits, long misses, long evictions, int size) {
    }

    private record RuleKey(double gasConstant, double molarVolume, double criticalChi,
                           List<FluidRules.Interaction.Override> overrides) {
        static RuleKey of(FluidRules.Interaction rules) {
            FluidRules.Interaction current = rules == null
                    ? FluidRules.Interaction.DEFAULT : rules;
            return new RuleKey(current.gasConstant(), current.molarVolume(),
                    current.criticalChi(), List.copyOf(current.overrides()));
        }
    }

    private record Key(long tableFingerprint, RuleKey rules, long ruleHash, FluidContent content) {
    }

    public synchronized LiquidEquilibrium.Result solve(ElementTable table, FluidContent content,
                                                       FluidRules.Interaction rules, long ruleHash) {
        if (table == null || content == null) {
            return LiquidEquilibrium.solve(table, content, rules);
        }
        Key key = new Key(fingerprint(table), RuleKey.of(rules), ruleHash, content);
        LiquidEquilibrium.Result cached = entries.get(key);
        if (cached != null) {
            hits++;
            return cached;
        }
        misses++;
        LiquidEquilibrium.Result solved = LiquidEquilibrium.solve(table, content, rules);
        entries.put(key, solved);
        if (entries.size() > maxEntries) {
            Iterator<Map.Entry<Key, LiquidEquilibrium.Result>> iterator = entries.entrySet().iterator();
            while (entries.size() > maxEntries && iterator.hasNext()) {
                iterator.next();
                iterator.remove();
                evictions++;
            }
        }
        return solved;
    }

    public synchronized void invalidate() {
        entries.clear();
    }

    public synchronized int size() {
        return entries.size();
    }

    public synchronized Stats stats() {
        return new Stats(hits, misses, evictions, entries.size());
    }

    private static long fingerprint(ElementTable table) {
        long hash = table.seed();
        hash = 31L * hash + table.elements().hashCode();
        return hash;
    }
}
