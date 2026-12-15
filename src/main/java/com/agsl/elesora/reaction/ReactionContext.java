package com.agsl.elesora.reaction;

import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.TagRegistry;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record ReactionContext(
        ElementTable table,
        Compound a,
        Compound b,
        Compound catalyst,
        ReactionEnvironment environment,
        double resistance
) {
    public ReactionContext {
        if (environment == null) {
            environment = ReactionEnvironment.fixed(0.0, 0.0);
        }
    }

    public ReactionContext(ElementTable table, Compound a, Compound b, Compound catalyst,
                           ReactionEnvironment environment) {
        this(table, a, b, catalyst, environment, 0.0);
    }

    public ReactionContext(ElementTable table, Compound a, Compound b,
                           ReactionEnvironment environment) {
        this(table, a, b, null, environment, 0.0);
    }

    public double barrierFactor() {
        return 1.0 / (1.0 + Math.max(0.0, resistance));
    }

    public Compound compound(String slot) {
        return "b".equals(slot) ? b : a;
    }

    public boolean hasCatalyst() {
        return catalyst != null;
    }

    public List<String> tags(Compound compound) {
        return TagRegistry.compoundTags(table, compound);
    }

    public Set<String> tagSet(Compound compound) {
        return new HashSet<>(tags(compound));
    }
}
