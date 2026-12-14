package com.agsl.elesora.materialize.gas;

import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class GasDaltonTest {
    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "X", "x", 1, 2.0, 3.0, 4.0, 5.0,
                List.of(), false);
        Element second = new Element(1, 1, 2, "Y", "y", 2, 3.0, 4.0, 5.0, 6.0,
                List.of(), false);
        return new ElementTable(0L, List.of(first, second));
    }

    @Test
    void formulaParsesIntoCanonicalCounts() {
        ElementTable table = table();
        List<ElementCount> counts = GasFormula.parse(table, "X2Y3");
        assertEquals(List.of(new ElementCount(0, 2), new ElementCount(1, 3)), counts);
        assertEquals(counts, GasFormula.parse(table, "Y3X2"));
    }

    @Test
    void partialPressuresAddUp() {
        ElementTable table = table();
        GasGrid grid = new GasGrid();
        grid.inject(table, 0.5, 0.5, 0.5, GasFormula.parse(table, "X2"), 2.0, 300.0);
        grid.inject(table, 0.5, 0.5, 0.5, GasFormula.parse(table, "Y2"), 1.0, 300.0);
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        assertEquals(2, node.parts().size());
        assertEquals(3.0, node.amount(), 1.0e-6);
        GasSubstance first = GasSubstance.of(table, GasFormula.parse(table, "X2"));
        GasSubstance second = GasSubstance.of(table, GasFormula.parse(table, "Y2"));
        double firstPressure = grid.partialPressureAt(0, 0, 0, first);
        double secondPressure = grid.partialPressureAt(0, 0, 0, second);
        double unit = 300.0 * ThermoHolder.get().gasConstant();
        assertEquals(2.0 * unit, firstPressure, 1.0e-6);
        assertEquals(1.0 * unit, secondPressure, 1.0e-6);
        assertEquals(3.0 * unit, firstPressure + secondPressure, 1.0e-6);
    }

    @Test
    void parcelsShareTheCellVolume() {
        ElementTable table = table();
        GasGrid grid = new GasGrid();
        grid.inject(table, 0.5, 0.5, 0.5, GasFormula.parse(table, "X2"), 2.0, 300.0);
        grid.inject(table, 0.5, 0.5, 0.5, GasFormula.parse(table, "Y2"), 1.0, 300.0);
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        double volume = 0.0;
        for (GasParcel parcel : node.parts().values()) {
            volume += parcel.volume();
        }
        assertEquals(1.0, volume, 1.0e-6);
        for (GasParcel parcel : node.parts().values()) {
            assertEquals(parcel.moles() / 3.0, parcel.volume(), 1.0e-6);
        }
    }

    @Test
    void mixingConservesMoles() {
        ElementTable table = table();
        GasGrid grid = new GasGrid();
        grid.inject(table, 0.5, 0.5, 0.5, GasFormula.parse(table, "X2"), 4.0, 300.0);
        grid.inject(table, 0.5, 0.5, 0.5, GasFormula.parse(table, "Y2"), 2.0, 300.0);
        for (int tick = 0; tick < 20; tick++) {
            grid.tick(300.0, (GasGrid.Conductance) null);
        }
        assertEquals(6.0, grid.totalMoles(), 0.02);
        assertTrue(grid.size() > 1);
    }

    @Test
    void halvingFreeVolumeDoublesPressure() {
        GasGrid.Conductance blocked = (a, b, c, d, e, f) -> 0.0;
        GasGrid open = new GasGrid();
        open.inject(0.5, 0.5, 0.5, 2.0, 300.0, 0xFF0000, 0.5);
        open.tick(300.0, blocked, (x, y, z) -> 1.0);
        double full = open.pressureAt(0, 0, 0);
        GasGrid compressed = new GasGrid();
        compressed.inject(0.5, 0.5, 0.5, 2.0, 300.0, 0xFF0000, 0.5);
        compressed.tick(300.0, blocked, (x, y, z) -> 0.5);
        double half = compressed.pressureAt(0, 0, 0);
        assertEquals(full * 2.0, half, 1.0e-6);
        assertEquals(2.0, compressed.totalMoles(), 1.0e-6);
        assertEquals(0.5, compressed.freeVolumeAt(0, 0, 0), 1.0e-6);
    }
}
