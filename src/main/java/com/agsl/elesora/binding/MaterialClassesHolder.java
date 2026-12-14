package com.agsl.elesora.binding;

public final class MaterialClassesHolder {
    private static volatile MaterialClasses classes = MaterialClasses.EMPTY;

    private MaterialClassesHolder() {
    }

    public static MaterialClasses get() {
        return classes;
    }

    public static void set(MaterialClasses value) {
        classes = value == null ? MaterialClasses.EMPTY : value;
    }
}
