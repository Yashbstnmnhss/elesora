package com.agsl.elesora.presentation.client;

import com.agsl.elesora.platform.network.ElementTablePayload;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.List;

public final class ElementTableState {
    private static volatile ElementTable table = new ElementTable(0L, List.of());

    private ElementTableState() {
    }

    public static void accept(ElementTablePayload payload) {
        table = payload.table();
    }

    public static boolean ready() {
        return !table.elements().isEmpty();
    }

    public static ElementTable table() {
        return table;
    }

    public static Element element(int index) {
        if (index < 0 || index >= table.elements().size()) {
            return null;
        }
        Element element = table.at(index);
        return element.index() == index ? element : find(index);
    }

    public static void clear() {
        table = new ElementTable(0L, List.of());
    }

    private static Element find(int index) {
        for (Element element : table.elements()) {
            if (element.index() == index) {
                return element;
            }
        }
        return null;
    }
}
