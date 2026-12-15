package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubstanceLiquidBlockEntityTest {
    private static final CompositionData FIRST = new CompositionData("A",
            List.of(new ElementCount(0, 2)));
    private static final CompositionData SECOND = new CompositionData("B",
            List.of(new ElementCount(1, 1)));

    @Test
    void splitConservesVolumeAndMolesAcrossSpecies() {
        ContentCell source = new ContentCell(0.5, Map.of(FIRST, 2.0, SECOND, 1.0), 320.0);
        SubstanceLiquidBlockEntity.Split parts = SubstanceLiquidBlockEntity.split(source, 0.2);

        assertEquals(0.2, parts.portion().volume(), 1.0e-12);
        assertEquals(0.3, parts.remaining().volume(), 1.0e-12);
        assertEquals(source.totalMoles(),
                parts.portion().totalMoles() + parts.remaining().totalMoles(), 1.0e-12);
        assertEquals(0.8, parts.portion().moles().get(FIRST), 1.0e-12);
        assertEquals(0.4, parts.portion().moles().get(SECOND), 1.0e-12);
        assertEquals(1.2, parts.remaining().moles().get(FIRST), 1.0e-12);
        assertEquals(0.6, parts.remaining().moles().get(SECOND), 1.0e-12);
        assertEquals(320.0, parts.portion().temperature());
        assertEquals(2.0, source.moles().get(FIRST));
        assertEquals(1.0, source.moles().get(SECOND));
    }

    @Test
    void splitCapsAtTheSourceVolume() {
        ContentCell source = new ContentCell(0.5, Map.of(FIRST, 2.0), 300.0);
        SubstanceLiquidBlockEntity.Split parts = SubstanceLiquidBlockEntity.split(source, 2.0);

        assertEquals(source, parts.portion());
        assertTrue(parts.remaining().empty());
    }

    @Test
    void splitOfNothingStaysNothing() {
        SubstanceLiquidBlockEntity.Split empty =
                SubstanceLiquidBlockEntity.split(ContentCell.EMPTY, 0.5);
        assertTrue(empty.portion().empty());
        assertEquals(ContentCell.EMPTY, empty.remaining());

        ContentCell source = new ContentCell(0.5, Map.of(FIRST, 2.0), 300.0);
        SubstanceLiquidBlockEntity.Split zero =
                SubstanceLiquidBlockEntity.split(source, 0.0);
        assertTrue(zero.portion().empty());
        assertEquals(source, zero.remaining());
    }

    @Test
    void splitKeepsTraceSpeciesInsteadOfRoundingThemAway() {
        ContentCell source = new ContentCell(0.1, Map.of(FIRST, 1.0e-12), 300.0);
        SubstanceLiquidBlockEntity.Split parts = SubstanceLiquidBlockEntity.split(source, 0.05);

        assertEquals(5.0e-13, parts.portion().moles().get(FIRST), 1.0e-24);
        assertEquals(5.0e-13, parts.remaining().moles().get(FIRST), 1.0e-24);
        assertEquals(1.0e-12,
                parts.portion().totalMoles() + parts.remaining().totalMoles(), 1.0e-24);
    }
}
