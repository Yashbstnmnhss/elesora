package com.agsl.elesora.binding;

public final class AxisMapHolder {
    private static volatile AxisMap map = AxisMap.EMPTY;

    private AxisMapHolder() {
    }

    public static AxisMap get() {
        return map;
    }

    public static void set(AxisMap value) {
        map = value == null ? AxisMap.EMPTY : value;
    }
}
