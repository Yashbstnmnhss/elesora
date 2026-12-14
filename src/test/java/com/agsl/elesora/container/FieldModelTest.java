package com.agsl.elesora.container;

import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.ThermoRulesExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class FieldModelTest {
    @Test
    void heatFallsOffWithDistance() {
        HeatField field = new HeatField();
        field.add(new HeatSource(0, 0, 0, 120.0, 2.5));
        double near = field.temperatureAt(293.0, 1.0, 0.0, 0.0);
        double mid = field.temperatureAt(293.0, 5.0, 0.0, 0.0);
        double far = field.temperatureAt(293.0, 20.0, 0.0, 0.0);
        assertTrue(near > mid, "closer is hotter");
        assertTrue(mid > far, "farther is cooler");
        assertTrue(far < 294.0, "far field returns to ambient: " + far);
    }

    @Test
    void heatSourcesSuperpose() {
        HeatField single = new HeatField();
        single.add(new HeatSource(0, 0, 0, 60.0, 3.0));
        HeatField doubleField = new HeatField();
        doubleField.add(new HeatSource(0, 0, 0, 60.0, 3.0));
        doubleField.add(new HeatSource(0, 0, 0, 60.0, 3.0));
        double one = single.temperatureAt(293.0, 2.0, 0.0, 0.0);
        double two = doubleField.temperatureAt(293.0, 2.0, 0.0, 0.0);
        assertTrue(two > one, "two sources must be hotter than one");
        assertEquals(293.0 + 2 * (one - 293.0), two, 0.05);
    }

    @Test
    void flockRespectsBudgetAndDecays() {
        GasGrid field = new GasGrid();
        field.setBudget(10);
        field.setDecay(0.01);
        for (int i = 0; i < 50; i++) {
            field.inject(i * 2.0, 0, 0, 1.0, 400.0);
        }
        assertEquals(10, field.size(), "injection must not exceed budget");

        double before = field.nodes().stream().mapToDouble(GasGrid.Node::amount).sum();
        for (int tick = 0; tick < 40; tick++) {
            field.tick(293.0, 0.0, 0.0, 0.0);
        }
        double after = field.nodes().stream().mapToDouble(GasGrid.Node::amount).sum();
        assertTrue(after < before, "gas decays over time: " + before + " -> " + after);
    }

    @Test
    void flockTemperatureRelaxesToAmbient() {
        GasGrid field = new GasGrid();
        field.inject(0, 0, 0, 1.0, 600.0);
        double hot = field.sampleTemperature(0, 0, 0, 1.0);
        for (int tick = 0; tick < 200; tick++) {
            field.tick(293.0, 0.0, 0.0, 0.0);
        }
        double cooled = field.sampleTemperature(0, 0, 0, 1.0);
        assertTrue(cooled < hot, "field cools toward ambient: " + hot + " -> " + cooled);
    }

    @Test
    void sealedPressureIsDerivedFromContents() {
        ThermoSystem system = new ThermoSystem(Boundary.SEALED, ThermalBoundary.INSULATING, 300.0, 1.0, 16);
        system.add("gas-a", 8);
        double low = system.pressure();
        system.add("gas-a", 8);
        double high = system.pressure();
        assertTrue(high > low, "more gas means higher pressure: " + low + " -> " + high);
        assertEquals(16 * 0.012 * 300.0 / 16, high, 0.001);
    }

    @Test
    void insulatingSystemsRelaxSlower() {
        Ambient ambient = new Ambient(293.0, 1.0, 0.5, "oxidizing", 15);
        ThermoSystem conductive = new ThermoSystem(Boundary.SEALED, ThermalBoundary.CONDUCTIVE, 800.0, 1.0, 16);
        ThermoSystem insulating = new ThermoSystem(Boundary.SEALED, ThermalBoundary.INSULATING, 800.0, 1.0, 16);
        conductive.relaxTowards(ambient, 0.2);
        insulating.relaxTowards(ambient, 0.2);
        assertTrue(insulating.temperature() > conductive.temperature(),
                "insulation keeps heat: " + insulating.temperature() + " vs " + conductive.temperature());
    }

    @Test
    void leakRateFollowsMassBoundary() {
        ThermoSystem system = new ThermoSystem(Boundary.SEMI, 300.0, 1.0, 8);
        assertEquals(1.0, system.leakRate(Boundary.OPEN, 0.5), 0.001);
        assertEquals(0.5, system.leakRate(Boundary.SEMI, 0.5), 0.001);
        assertEquals(0.0, system.leakRate(Boundary.SEALED, 0.5), 0.001);
    }
}
