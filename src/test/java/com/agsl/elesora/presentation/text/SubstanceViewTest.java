package com.agsl.elesora.presentation.text;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class SubstanceViewTest {
    private static final List<ElementShare> ELEMENTS = List.of(
            new ElementShare("Xx", 2, 0xFF112233, 2.0 / 3.0, true),
            new ElementShare("Yy", 1, 0xFF445566, 1.0 / 3.0, true));

    @Test
    void compoundUsesElementBarOnly() {
        SubstanceView view = SubstanceView.of(ELEMENTS, List.of(), new LiquidLayerChips(List.of()));

        assertEquals(SubstanceView.CompositionForm.COMPOUND, view.compositionForm());
        assertEquals(1, view.bars().size());
        assertInstanceOf(CompositionBar.class, view.bars().getFirst());
    }

    @Test
    void mixtureUsesLayerBarThenElementBar() {
        LiquidLayerChips layers = new LiquidLayerChips(List.of(
                new LiquidLayerChips.Chip(0xAA1122, 0.5, "Aa2"),
                new LiquidLayerChips.Chip(0x22BB33, 0.5, "Bb2")));
        SubstanceView view = SubstanceView.of(ELEMENTS, List.of(), layers);

        assertEquals(SubstanceView.CompositionForm.MIXTURE, view.compositionForm());
        assertEquals(2, view.bars().size());
        assertInstanceOf(LiquidLayerChips.class, view.bars().get(0));
        assertInstanceOf(CompositionBar.class, view.bars().get(1));
    }

    @Test
    void compositeUsesPartsBarThenElementBar() {
        SubstanceView view = SubstanceView.of(ELEMENTS,
                List.of("head Fe2", "handle C6"), new LiquidLayerChips(List.of()));

        assertEquals(SubstanceView.CompositionForm.COMPOSITE, view.compositionForm());
        assertEquals(2, view.bars().size());
        assertInstanceOf(PartsBar.class, view.bars().get(0));
        assertInstanceOf(CompositionBar.class, view.bars().get(1));
    }

    @Test
    void compositeWithLayeredContentsShowsBothIndependentViews() {
        LiquidLayerChips layers = new LiquidLayerChips(List.of(
                new LiquidLayerChips.Chip(0xAA1122, 0.5, "Aa2"),
                new LiquidLayerChips.Chip(0x22BB33, 0.5, "Bb2")));
        SubstanceView view = SubstanceView.of(ELEMENTS, List.of("shell glass", "content sample"), layers);
        assertEquals(SubstanceView.CompositionForm.COMPOSITE, view.compositionForm());
        assertEquals(3, view.bars().size());
        assertInstanceOf(PartsBar.class, view.bars().get(0));
        assertInstanceOf(LiquidLayerChips.class, view.bars().get(1));
        assertInstanceOf(CompositionBar.class, view.bars().get(2));
    }

    @Test
    void singleElementCompoundNeedsNoBar() {
        SubstanceView view = SubstanceView.of(List.of(
                new ElementShare("Xx", 2, 0xFF112233, 1.0, true)),
                List.of(), new LiquidLayerChips(List.of()));

        assertEquals(SubstanceView.CompositionForm.COMPOUND, view.compositionForm());
        assertEquals(0, view.bars().size());
    }
}
