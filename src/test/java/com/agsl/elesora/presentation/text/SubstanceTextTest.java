package com.agsl.elesora.presentation.text;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubstanceTextTest {
    @Test
    void plainFormulaUsesSymbolsAndUnicodeSubscripts() {
        List<ElementShare> shares = List.of(
                new ElementShare("Xx", 2, 0xFF112233, 2.0 / 3.0, true),
                new ElementShare("Yy", 1, 0xFF445566, 1.0 / 3.0, true));

        assertEquals("Xx2Yy", SubstanceText.plain(shares));
        assertTrue(SubstanceText.complete(shares));
    }

    @Test
    void unknownShareFallsBackToServerFormula() {
        List<ElementShare> shares = List.of(new ElementShare("?", 3, 0xFFAAAAAA, 1.0, false));

        assertEquals("Q3", SubstanceText.formula("Q3", shares, 0xFFFFFF).getString());
        assertFalse(SubstanceText.complete(shares));
    }

    @Test
    void emptyCompositionFallsBackOrShowsUnknown() {
        assertEquals("Q3", SubstanceText.formula("Q3", List.of(), 0xFFFFFF).getString());
        assertEquals("?", SubstanceText.formula("", List.of(), 0xFFFFFF).getString());
    }

    @Test
    void unknownSharesNeverEmbedTheirCountInTheSymbol() {
        List<ElementShare> shares = List.of(
                new ElementShare("Ab", 1, 0x112233, 1.0 / 3.0, true),
                new ElementShare("Cd", 2, 0xAAAAAA, 2.0 / 3.0, false));

        assertEquals("Ab?", SubstanceText.plain(shares));
    }

    @Test
    void percentIsBoundToFraction() {
        assertEquals(46, new ElementShare("Xx", 1, 0xFFFFFF, 0.456, true).percent());
        assertEquals(0, new ElementShare("Yy", 1, 0xFFFFFF, -1.0, true).percent());
        assertEquals(100, new ElementShare("Zz", 1, 0xFFFFFF, 2.0, true).percent());
    }

    @Test
    void numbersUseOneDecimalForDisplay() {
        assertEquals("12.3", SubstanceText.number(12.3456));
        assertEquals("0.0", SubstanceText.number(0.0));
    }

    @Test
    void fallbackFormulaCopiesPlainText() {
        Component text = SubstanceText.formula("Q3", List.of(), 0xFFFFFF);
        assertNotNull(text.getStyle().getClickEvent());
        assertEquals(net.minecraft.network.chat.ClickEvent.Action.COPY_TO_CLIPBOARD,
                text.getStyle().getClickEvent().getAction());
        assertEquals("Q3", text.getStyle().getClickEvent().getValue());
    }

    @Test
    void componentTypesAreBuiltFromPrimitives() {
        Component label = SubstanceText.labeled("elesora.tooltip.formula", "Xx2", 0xAAAAAA);
        assertEquals("elesora.tooltip.formula", label.getContents() instanceof
                net.minecraft.network.chat.contents.TranslatableContents contents
                ? contents.getKey() : "");
        assertEquals("?", SubstanceText.unknown().getString());
    }
}
