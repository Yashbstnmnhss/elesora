package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LiquidLayersBudgetTest {
    private static CompositionData species(String formula, int count) {
        return new CompositionData(formula, List.of(new ElementCount(0, count)));
    }

    @Test
    void speciesBudgetKeepsTheLargestByMoles() {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        for (int index = 0; index < 30; index++) {
            moles.put(species(String.format("S%02d", index), 1 + index), 1.0 + index);
        }
        List<CompositionData> kept = LiquidLayers.selectSpecies(moles, 4);
        assertEquals(4, kept.size());
        assertEquals(List.of(species("S29", 30), species("S28", 29), species("S27", 28),
                species("S26", 27)), kept);
    }

    @Test
    void speciesBudgetAboveCountKeepsEverything() {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(species("A", 1), 1.0);
        moles.put(species("B", 2), 2.0);
        assertEquals(2, LiquidLayers.selectSpecies(moles, 24).size());
    }

    @Test
    void layerVolumeUsesMassShareWhenAvailable() {
        assertEquals(6.0, LiquidLayers.layerVolume(3.0, 10.0, 20.0, 5.0, 10.0), 1.0e-9);
    }

    @Test
    void layerVolumeFallsBackToMoleShareWithoutMass() {
        assertEquals(10.0, LiquidLayers.layerVolume(0.0, 0.0, 20.0, 5.0, 10.0), 1.0e-9);
        assertEquals(0.0, LiquidLayers.layerVolume(0.0, 0.0, 20.0, 0.0, 0.0), 1.0e-9);
    }
}
