package com.agsl.elesora.element;

public final class ElementTableHolder {
    private static ElementTable table;

    private ElementTableHolder() {
    }

    public static ElementTable get() {
        return table;
    }

    public static void set(ElementTable newTable) {
        table = newTable;
    }
}
