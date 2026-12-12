package com.agsl.elesora.presentation.text;

import net.minecraft.network.chat.Component;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;

public final class FormulaText {
    private static final char[] SUBSCRIPTS = {
            '₀', '₁', '₂', '₃', '₄',
            '₅', '₆', '₇', '₈', '₉'
    };

    private FormulaText() {
    }

    public static Component of(ElementTable table, Compound compound) {
        StringBuilder builder = new StringBuilder();
        for (ElementCount entry : compound.composition()) {
            builder.append(table.at(entry.elementIndex()).symbol());
            if (entry.count() > 1) {
                builder.append(subscript(entry.count()));
            }
        }
        return Component.literal(builder.toString());
    }

    public static String subscript(int value) {
        if (value <= 1) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        String digits = Integer.toString(value);
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(i) - '0';
            if (digit >= 0 && digit < SUBSCRIPTS.length) {
                builder.append(SUBSCRIPTS[digit]);
            }
        }
        return builder.toString();
    }
}
