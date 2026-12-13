package com.agsl.elesora.presentation;

import com.agsl.elesora.presentation.client.ElementColor;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.List;

public final class SubstanceTint {
    public static final int NEUTRAL = 0xB8C6D9;

    private SubstanceTint() {
    }

    public static int of(ElementTable table, List<ElementCount> counts) {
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
            int tint = ElementColor.of(element);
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
