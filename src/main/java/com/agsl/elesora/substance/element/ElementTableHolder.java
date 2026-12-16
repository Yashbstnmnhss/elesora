package com.agsl.elesora.substance.element;

import java.util.concurrent.atomic.AtomicLong;

public final class ElementTableHolder {
    private static ElementTable table;
    private static final AtomicLong REVISION = new AtomicLong();

    private ElementTableHolder() {
    }

    public static ElementTable get() {
        return table;
    }

    public static void set(ElementTable newTable) {
        table = newTable;
        REVISION.incrementAndGet();
    }

    public static long revision() {
        return REVISION.get();
    }
}
