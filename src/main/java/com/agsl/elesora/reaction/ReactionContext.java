package com.agsl.elesora.reaction;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.ElementCount;
import com.agsl.elesora.element.ElementTable;
import com.agsl.elesora.element.TagRegistry;

public record ReactionContext(
        ElementTable table,
        Compound a,
        Compound b,
        Compound catalyst,
        double temperature,
        double pressure
) {
    public ReactionContext(ElementTable table, Compound a, Compound b,
                           double temperature, double pressure) {
        this(table, a, b, null, temperature, pressure);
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
