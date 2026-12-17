package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTint;

import java.util.List;

public final class LiquidTint {
    public static final int NEUTRAL = 0xB8C6D9;

    @FunctionalInterface
    public interface Resolver {
        int tint(ElementTable table, List<ElementCount> counts);
    }

    public static final Resolver DEFAULT = LiquidTint::derived;

    private LiquidTint() {
    }

    private static int derived(ElementTable table, List<ElementCount> counts) {
        if (table == null || counts == null || counts.isEmpty()) {
            return NEUTRAL;
        }
        double red = 0.0;
        double green = 0.0;
        double blue = 0.0;
        double atoms = 0.0;
        for (ElementCount entry : counts) {
            if (entry.elementIndex() < 0 || entry.elementIndex() >= table.elements().size()) {
                continue;
            }
            Element element = table.at(entry.elementIndex());
            int tint = ElementTint.of(element);
            red += ((tint >> 16) & 0xFF) * entry.count();
            green += ((tint >> 8) & 0xFF) * entry.count();
            blue += (tint & 0xFF) * entry.count();
            atoms += entry.count();
        }
        if (atoms <= 0.0) {
            return NEUTRAL;
        }
        return (((int) Math.round(red / atoms)) << 16)
                | (((int) Math.round(green / atoms)) << 8)
                | ((int) Math.round(blue / atoms));
    }
}
