package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LatentHeatTest {
    @Test
    void latentEnergyScalesWithAtoms() {
        assertTrue(LatentHeat.energy(4) > LatentHeat.energy(2));
        assertTrue(LatentHeat.energy(2) > 0.0);
    }

    @Test
    void evaporationCoolsAndCondensationWarms() {
        ElementTable table = table();
        List<ElementCount> counts = List.of(new ElementCount(0, 4));
        assertTrue(LatentHeat.drop(table, counts, 2) > 0.0);
        assertTrue(LatentHeat.rise(table, counts, 2) > 0.0);
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 5, 9.0, 6, 7.0,
                        List.of(), false)));
    }
}
