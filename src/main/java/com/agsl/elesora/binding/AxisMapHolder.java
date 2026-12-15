package com.agsl.elesora.binding;

import java.util.concurrent.atomic.AtomicLong;

public final class AxisMapHolder {
    private static volatile AxisMap map = AxisMap.EMPTY;
    private static final AtomicLong REVISION = new AtomicLong();

    private AxisMapHolder() {
    }

    public static AxisMap get() {
        return map;
    }

    public static void set(AxisMap value) {
        map = value == null ? AxisMap.EMPTY : value;
        REVISION.incrementAndGet();
    }

    public static long revision() {
        return REVISION.get();
    }
}
