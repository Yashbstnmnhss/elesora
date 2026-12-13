package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GasFormula {
    private GasFormula() {
    }

    public static List<ElementCount> parse(ElementTable table, String text) {
        if (table == null) {
            throw new IllegalArgumentException("no element table");
        }
        Map<String, Integer> symbols = new HashMap<>();
        int maxLength = 1;
        for (Element element : table.elements()) {
            symbols.put(element.symbol(), element.index());
            maxLength = Math.max(maxLength, element.symbol().length());
        }
        List<ElementCount> counts = new ArrayList<>();
        int index = 0;
        while (index < text.length()) {
            int matched = -1;
            int length = 0;
            for (int size = Math.min(maxLength, text.length() - index); size >= 1; size--) {
                Integer element = symbols.get(text.substring(index, index + size));
                if (element != null) {
                    matched = element;
                    length = size;
                    break;
                }
            }
            if (matched < 0) {
                throw new IllegalArgumentException("unknown element at " + index);
            }
            index += length;
            int count = 0;
            while (index < text.length() && Character.isDigit(text.charAt(index))) {
                count = count * 10 + (text.charAt(index) - '0');
                index++;
            }
            if (count <= 0) {
                count = 1;
            }
            counts.add(new ElementCount(matched, count));
        }
        if (counts.isEmpty()) {
            throw new IllegalArgumentException("empty formula");
        }
        return GasSubstance.canonical(counts);
    }
}
