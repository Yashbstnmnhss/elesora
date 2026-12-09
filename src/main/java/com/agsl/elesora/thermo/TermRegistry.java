package com.agsl.elesora.thermo;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

public final class TermRegistry {
    private static final Map<String, ToDoubleFunction<TermContext>> TERMS = new HashMap<>();

    static {
        register("energy", ctx -> ctx.compound().energy());
        register("cohesion", ctx -> ctx.compound().cohesion());
        register("polarity", ctx -> ctx.compound().polarity());
        register("mass", ctx -> ctx.compound().mass());
        register("ring", ctx -> {
            var graph = ctx.compound().graph();
            return graph.size() >= 3 && graph.bonds().size() >= graph.size() ? 1.0 : 0.0;
        });
        register("network", ctx -> {
            var graph = ctx.compound().graph();
            return graph.size() >= 4 && graph.bonds().size() > graph.size() ? 1.0 : 0.0;
        });
        register("molecular", ctx -> {
            var graph = ctx.compound().graph();
            return graph.bonds().size() < graph.size() ? 1.0 : 0.0;
        });
        register("atom_count", TermContext::atomCount);
        register("phase", ctx -> ctx.rules().phaseEntropy()
                .getOrDefault(ctx.phase().name().toLowerCase(Locale.ROOT), 0.0));
        register("conductivity", ctx -> 0.0);
        register("insulation", ctx -> 0.0);
        register("hardness", ctx -> ctx.compound().cohesion());
        register("catalysis", ctx -> 0.0);
        register("strength", ctx -> ctx.compound().cohesion() * 0.5);
        register("blast_resistance", ctx -> 0.0);
        register("poison", ctx -> 0.0);
        register("antidote", ctx -> 0.0);
        register("light", ctx -> ctx.compound().energy() * 0.1);
        register("volatility", ctx -> ctx.compound().polarity() * 0.1);
        register("stability", ctx -> ctx.compound().stability());
    }

    private TermRegistry() {
    }

    public static void register(String id, ToDoubleFunction<TermContext> function) {
        TERMS.put(id, function);
    }

    public static double evaluate(String id, TermContext context) {
        ToDoubleFunction<TermContext> function = TERMS.get(id);
        return function == null ? 0.0 : function.applyAsDouble(context);
    }

    public static boolean has(String id) {
        return TERMS.containsKey(id);
    }
}
