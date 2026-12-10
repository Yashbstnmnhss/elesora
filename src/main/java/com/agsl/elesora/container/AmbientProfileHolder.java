package com.agsl.elesora.container;

public final class AmbientProfileHolder {
    private static volatile AmbientProfile profile = AmbientProfile.EMPTY;

    private AmbientProfileHolder() {
    }

    public static AmbientProfile get() {
        return profile;
    }

    public static void set(AmbientProfile value) {
        profile = value == null ? AmbientProfile.EMPTY : value;
    }
}
