package com.agsl.elesora.presentation.client;

import com.agsl.elesora.presentation.text.ElementShare;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.List;

public final class ElementShares {
    private ElementShares() {
    }

    public static List<ElementShare> of(ElementTable table, List<ElementCount> counts) {
        if (table == null || table.elements().isEmpty() || counts.isEmpty()) {
            return List.of();
        }
        int atoms = 0;
        for (ElementCount count : counts) {
            atoms += count.count();
        }
        if (atoms <= 0) {
            return List.of();
        }
        List<ElementShare> shares = new ArrayList<>(counts.size());
        for (ElementCount count : counts) {
            double fraction = (double) count.count() / atoms;
            Element element = elementAt(table, count.elementIndex());
            if (element == null) {
                shares.add(new ElementShare("?", count.count(), 0xFFAAAAAA, fraction, false));
                continue;
            }
            shares.add(new ElementShare(element.symbol(), count.count(), ElementColor.of(element),
                    fraction, true));
        }
        return List.copyOf(shares);
    }

    private static Element elementAt(ElementTable table, int index) {
        if (index < 0 || index >= table.elements().size()) {
            return null;
        }
        Element element = table.at(index);
        if (element.index() == index) {
            return element;
        }
        for (Element candidate : table.elements()) {
            if (candidate.index() == index) {
                return candidate;
            }
        }
        return null;
    }
}
