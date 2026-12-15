package com.agsl.elesora.binding.form;

public final class FormRulesHolder {
    private static volatile FormRules rules = FormRules.EMPTY;

    private FormRulesHolder() {
    }

    public static FormRules get() {
        return rules;
    }

    public static void set(FormRules value) {
        rules = value == null ? FormRules.EMPTY : value;
    }
}
