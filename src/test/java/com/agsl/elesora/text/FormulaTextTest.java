package com.agsl.elesora.presentation.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;

import net.minecraft.network.chat.Component;

class FormulaTextTest {
    @Test
    void subscriptsUseUnicodeDigits() {
        assertEquals("₂", FormulaText.subscript(2));
        assertEquals("₁₂", FormulaText.subscript(12));
        assertEquals("", FormulaText.subscript(1));
    }

    @Test
    void formulaUsesElementSymbolsAndSubscripts() {
        ElementTable table = ElementTableGenerator.generate(7L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
        Compound compound = CompoundGenerator.create(table, List.of(
                new ElementCount(0, 2), new ElementCount(1, 1)));
        Component text = FormulaText.of(table, compound);
        assertEquals(table.at(0).symbol() + "₂" + table.at(1).symbol(), text.getString());
        assertTrue(text.getString().length() > 0);
    }
}
