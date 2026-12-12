package com.agsl.elesora.binding;

public final class MineralHolder {
    private static volatile MineralRules rules = MineralRules.DEFAULT;

    private MineralHolder() {
    }

    public static MineralRules get() {
        return rules;
    }

    public static void set(MineralRules value) {
        rules = value == null ? MineralRules.DEFAULT : value;
    }
}
