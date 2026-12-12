package com.agsl.elesora.reaction;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.TagRegistry;

public record ReactionContext(
        ElementTable table,
        Compound a,
        Compound b,
        Compound catalyst,
        double temperature,
        double pressure,
        double resistance
) {
    public ReactionContext(ElementTable table, Compound a, Compound b, Compound catalyst,
                           double temperature, double pressure) {
        this(table, a, b, catalyst, temperature, pressure, 0.0);
    }

    public ReactionContext(ElementTable table, Compound a, Compound b,
                           double temperature, double pressure) {
        this(table, a, b, null, temperature, pressure, 0.0);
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
