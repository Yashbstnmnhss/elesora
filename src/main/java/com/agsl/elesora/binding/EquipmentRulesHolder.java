package com.agsl.elesora.binding;

public final class EquipmentRulesHolder {
    private static volatile EquipmentRules rules = EquipmentRules.DEFAULT;

    private EquipmentRulesHolder() {
    }

    public static EquipmentRules get() {
        return rules;
    }

    public static void set(EquipmentRules value) {
        rules = value == null ? EquipmentRules.DEFAULT : value;
    }
}
