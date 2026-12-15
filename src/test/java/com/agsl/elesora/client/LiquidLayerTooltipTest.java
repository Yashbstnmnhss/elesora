package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidLayerTooltipTest {
    private static final ElementTable TABLE = new ElementTable(7L, List.of(
            new Element(0, 1, 1, "A", "a", 2, 1.0, 1.0, 4, 2.0, List.of(), false),
            new Element(1, 1, 2, "B", "b", 3, 9.0, 9.0, 6, 9.0, List.of(), false)));
    private static final CompositionData LIGHT = new CompositionData("A2",
            List.of(new ElementCount(0, 2)));
    private static final CompositionData HEAVY = new CompositionData("AB",
            List.of(new ElementCount(0, 1), new ElementCount(1, 1)));

    @AfterEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void immiscibleSpeciesFormDensityOrderedLayers() {
        assertTrue(Math.abs(
                        com.agsl.elesora.materialize.liquid.Solubility.polarityOf(TABLE, HEAVY)
                                - com.agsl.elesora.materialize.liquid.Solubility
                                .polarityOf(TABLE, LIGHT))
                        > com.agsl.elesora.materialize.liquid.FluidRules.get().mixing()
                        .polarityGap(),
                "fixture species must be immiscible");
        ContentCell cell = new ContentCell(2.0,
                new LinkedHashMap<>(Map.of(LIGHT, 1.0, HEAVY, 1.0)));

        LiquidLayerChips chips = LiquidLayerTooltip.of(TABLE, cell);

        assertEquals(2, chips.chips().size());
        assertTrue(chips.layered());
        assertEquals(1.0, chips.chips().get(0).fraction() + chips.chips().get(1).fraction(),
                0.000001);
        assertFalse(chips.chips().get(0).label().isEmpty());
        assertFalse(chips.chips().get(1).label().isEmpty());
    }

    @Test
    void payloadCellKeepsFractionsAndTints() {
        LiquidFieldPayload.Cell cell = new LiquidFieldPayload.Cell(0, 64, 0, 2.0F, 0x123456,
                List.of(new LiquidFieldPayload.Layer(1.0F, 0xAA1122),
                        new LiquidFieldPayload.Layer(3.0F, 0x22BB33)));

        LiquidLayerChips chips = LiquidLayerTooltip.of(cell);

        assertEquals(2, chips.chips().size());
        assertEquals(0.25, chips.chips().get(0).fraction(), 0.000001);
        assertEquals(0.75, chips.chips().get(1).fraction(), 0.000001);
        assertEquals(0xAA1122, chips.chips().get(0).color());
        assertEquals(0x22BB33, chips.chips().get(1).color());
        assertTrue(LiquidLayerTooltip.layered(cell));
    }

    @Test
    void emptyCellsCarryNoLayers() {
        assertTrue(LiquidLayerTooltip.of(TABLE, ContentCell.EMPTY).chips().isEmpty());
        assertTrue(LiquidLayerTooltip.of((LiquidFieldPayload.Cell) null).chips().isEmpty());
        assertFalse(LiquidLayerTooltip.layered(null));
        assertFalse(LiquidLayerTooltip.layered(
                new LiquidFieldPayload.Cell(0, 0, 0, 1.0F, 0, List.of(
                        new LiquidFieldPayload.Layer(1.0F, 0xFFFFFF)))));
    }
}
