package com.agsl.elesora.container;

public final class ContainerRulesHolder {
    private static volatile ContainerRules rules = ContainerRules.EMPTY;

    private ContainerRulesHolder() {
    }

    public static ContainerRules get() {
        return rules;
    }

    public static void set(ContainerRules value) {
        rules = value == null ? ContainerRules.EMPTY : value;
    }
}
