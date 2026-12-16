package com.agsl.elesora.presentation.text;

import com.agsl.elesora.presentation.lang.NameOverrides;
import com.agsl.elesora.presentation.lang.NamingRules;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class NameView {
    private final Map<String, Projection> cache = new LinkedHashMap<>();
    private NamingRules rules;
    private NameOverrides overrides;
    private long version;

    public NameView(NamingRules rules, NameOverrides overrides, long version) {
        this.rules = rules;
        this.overrides = overrides;
        this.version = version;
    }

    public Projection resolve(String key, Supplier<String> generatedName, Supplier<String> generatedSymbol) {
        Projection cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        Projection projection = compute(key, generatedName, generatedSymbol);
        cache.put(key, projection);
        return projection;
    }

    public Projection className(String classId, Supplier<String> generatedSymbol) {
        String label = rules.label("class:" + classId);
        return resolve("class:" + classId, () -> label, generatedSymbol);
    }

    public Projection motifName(String motifId, Supplier<String> generatedSymbol) {
        String label = rules.label("motif:" + motifId);
        return resolve("motif:" + motifId, () -> label, generatedSymbol);
    }

    public void update(NamingRules newRules, NameOverrides newOverrides, long newVersion) {
        rules = newRules;
        overrides = newOverrides;
        version = newVersion;
        cache.clear();
    }

    public void invalidate(String key) {
        cache.remove(key);
    }

    public int cached() {
        return cache.size();
    }

    public long version() {
        return version;
    }

    private Projection compute(String key, Supplier<String> generatedName, Supplier<String> generatedSymbol) {
        String generated = generatedName.get();
        if (generated == null || generated.isEmpty() || rules.forbidden(generated)) {
            return new Projection(key, rules.unknown(), rules.unknownSymbol(), Source.UNKNOWN);
        }
        String symbol = generatedSymbol.get();
        if (symbol == null || symbol.isEmpty()) {
            symbol = rules.unknownSymbol();
        }
        String override = overrides.name(key);
        if (override != null && !override.isEmpty() && !rules.forbidden(override)) {
            return new Projection(key, override, symbol, Source.OVERRIDE);
        }
        return new Projection(key, generated, symbol, Source.GENERATED);
    }

    public record Projection(String key, String name, String symbol, Source source) {
    }

    public enum Source {
        GENERATED,
        OVERRIDE,
        UNKNOWN
    }
}
