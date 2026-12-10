package com.agsl.elesora.binding;

public final class VolumeHolder {
    private static volatile VolumeRules rules = VolumeRules.DEFAULT;

    private VolumeHolder() {
    }

    public static VolumeRules get() {
        return rules;
    }

    public static void set(VolumeRules value) {
        rules = value == null ? VolumeRules.DEFAULT : value;
    }
}
