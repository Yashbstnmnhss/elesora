package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.materialize.liquid.LiquidVapour;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class H1WbGasPartialPressureTest {
    private static final double TEMPERATURE = 300.0;
    private static final double LOW_MOLES = 0.5;
    private static final double HIGH_MOLES = 5.0;

    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "X", "x", 1, 2.0, 3.0, 4.0, 5.0,
                List.of(), false);
        Element second = new Element(1, 1, 2, "Y", "y", 2, 3.0, 4.0, 5.0, 6.0,
                List.of(), false);
        return new ElementTable(0L, List.of(first, second));
    }

    private static GasSubstance isomer(ElementTable table, long hash) {
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        GasSubstance base = GasSubstance.of(table, counts);
        return new GasSubstance(new SpeciesIdentity(counts, Optional.of(hash)),
                base.formula(), base.color(), base.density());
    }

    private static GasGrid gridWithBoth(GasSubstance low, GasSubstance high, boolean reversed) {
        GasGrid grid = new GasGrid();
        if (reversed) {
            assertTrue(grid.inject(high, 0.5, 0.5, 0.5, HIGH_MOLES, TEMPERATURE));
            assertTrue(grid.inject(low, 0.5, 0.5, 0.5, LOW_MOLES, TEMPERATURE));
        } else {
            assertTrue(grid.inject(low, 0.5, 0.5, 0.5, LOW_MOLES, TEMPERATURE));
            assertTrue(grid.inject(high, 0.5, 0.5, 0.5, HIGH_MOLES, TEMPERATURE));
        }
        return grid;
    }

    private static void printScenario(String scenario, GasGrid grid, GasSubstance low,
                                      GasSubstance high, long selectedHash) {
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        double volume = grid.freeVolumeAt(0, 0, 0);
        for (GasSubstance species : List.of(low, high)) {
            GasParcel parcel = node.parts().getOrDefault(species, new GasParcel(0.0, 0.0));
            double moles = parcel.moles();
            double pressure = grid.partialPressureAt(0, 0, 0, species);
            long hash = species.identity().structureHash().orElseThrow();
            System.out.println("H1WbD24 | " + scenario
                    + " | hash=" + hash
                    + " | n=" + moles
                    + " | V=" + volume
                    + " | T=" + node.temperature()
                    + " | partialPressure=" + pressure
                    + " | selected=" + (hash == selectedHash));
        }
    }

    private static void assertNoPressureKeys(CompoundTag tag, String path) {
        for (String key : tag.getAllKeys()) {
            assertFalse(key.toLowerCase(Locale.ROOT).contains("pressure"),
                    path + "/" + key);
            Tag child = tag.get(key);
            if (child instanceof CompoundTag compound) {
                assertNoPressureKeys(compound, path + "/" + key);
            } else if (child instanceof ListTag list) {
                for (int index = 0; index < list.size(); index++) {
                    Tag item = list.get(index);
                    if (item instanceof CompoundTag compound) {
                        assertNoPressureKeys(compound, path + "/" + key + "[" + index + "]");
                    }
                }
            }
        }
    }

    @Test
    void sameFormulaIsomersExposeSeparateMolesVolumeTemperatureAndPartialPressure() {
        ElementTable table = table();
        GasSubstance low = isomer(table, 11L);
        GasSubstance high = isomer(table, 22L);
        assertEquals(low.formula(), high.formula());
        assertEquals(low.counts(), high.counts());
        assertNotEquals(low, high);
        GasGrid grid = gridWithBoth(low, high, false);
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        assertNotNull(node);
        assertEquals(2, node.parts().size());
        double gasConstant = ThermoHolder.get().gasConstant();
        double volume = grid.freeVolumeAt(0, 0, 0);
        assertEquals(1.0, volume, 1.0e-12);
        assertEquals(TEMPERATURE, node.temperature(), 1.0e-12);
        assertEquals(LOW_MOLES + HIGH_MOLES, node.amount(), 1.0e-12);
        double lowPartial = LOW_MOLES * gasConstant * TEMPERATURE / volume;
        double highPartial = HIGH_MOLES * gasConstant * TEMPERATURE / volume;
        assertEquals(lowPartial, grid.partialPressureAt(0, 0, 0, low), 1.0e-12);
        assertEquals(highPartial, grid.partialPressureAt(0, 0, 0, high), 1.0e-12);
        assertTrue(highPartial > lowPartial);
        Map<GasSubstance, Double> bySpecies = grid.pressuresBySpecies(0.5, 0.5, 0.5, 1.0);
        assertEquals(2, bySpecies.size());
        assertEquals(lowPartial, bySpecies.get(low), 1.0e-12);
        assertEquals(highPartial, bySpecies.get(high), 1.0e-12);
        assertEquals(lowPartial + highPartial,
                grid.partialPressure(0.5, 0.5, 0.5, 1.0, low.formula()), 1.0e-12);
        assertEquals(lowPartial + highPartial, grid.pressureAt(0.5, 0.5, 0.5), 1.0e-12);
        assertEquals(LOW_MOLES + HIGH_MOLES,
                grid.speciesAt(0.5, 0.5, 0.5, 1.0).get(low.formula()), 1.0e-12);
        printScenario("initial", grid, low, high, -1L);
    }

    @Test
    void swappedInjectionOrderKeepsIdentityStateAndFormulaAbsorbSelection() {
        ElementTable table = table();
        GasSubstance low = isomer(table, 11L);
        GasSubstance high = isomer(table, 22L);
        GasGrid forward = gridWithBoth(low, high, false);
        GasGrid reversed = gridWithBoth(low, high, true);
        GasGrid.Node forwardNode = forward.nodeAt(0, 0, 0);
        GasGrid.Node reversedNode = reversed.nodeAt(0, 0, 0);
        assertEquals(forwardNode.amount(), reversedNode.amount(), 1.0e-12);
        assertEquals(forwardNode.temperature(), reversedNode.temperature(), 1.0e-12);
        assertEquals(forward.freeVolumeAt(0, 0, 0), reversed.freeVolumeAt(0, 0, 0), 1.0e-12);
        assertEquals(forwardNode.parts().get(low).moles(),
                reversedNode.parts().get(low).moles(), 1.0e-12);
        assertEquals(forwardNode.parts().get(high).moles(),
                reversedNode.parts().get(high).moles(), 1.0e-12);
        assertEquals(forward.partialPressureAt(0, 0, 0, low),
                reversed.partialPressureAt(0, 0, 0, low), 1.0e-12);
        assertEquals(forward.partialPressureAt(0, 0, 0, high),
                reversed.partialPressureAt(0, 0, 0, high), 1.0e-12);
        Map<GasSubstance, Double> forwardPressures = forward.pressuresBySpecies(0.5, 0.5, 0.5, 1.0);
        Map<GasSubstance, Double> reversedPressures = reversed.pressuresBySpecies(0.5, 0.5, 0.5, 1.0);
        assertEquals(forwardPressures, reversedPressures);
        Map<GasSubstance, Double> forwardCollected = new LinkedHashMap<>();
        Map<GasSubstance, Double> reversedCollected = new LinkedHashMap<>();
        assertEquals(0.5, forward.absorb(0.5, 0.5, 0.5, 1.0, low.formula(), 0.5, forwardCollected), 1.0e-12);
        assertEquals(0.5, reversed.absorb(0.5, 0.5, 0.5, 1.0, low.formula(), 0.5, reversedCollected), 1.0e-12);
        assertEquals(1, forwardCollected.size());
        assertEquals(forwardCollected, reversedCollected);
        GasSubstance selected = forwardCollected.keySet().iterator().next();
        assertEquals(Optional.of(11L), selected.identity().structureHash());
        assertEquals(0.0, forward.nodeAt(0, 0, 0).parts().getOrDefault(low,
                new GasParcel(0.0, 0.0)).moles(), 1.0e-12);
        assertEquals(HIGH_MOLES, forward.nodeAt(0, 0, 0).parts().get(high).moles(), 1.0e-12);
        printScenario("forward-absorb", forward, low, high, 11L);
        printScenario("reversed-absorb", reversed, low, high, 11L);
    }

    @Test
    void formulaAbsorbSelectsLowerPressureIsomerUnderCurrentIdentityOrder() {
        ElementTable table = table();
        GasSubstance low = isomer(table, 11L);
        GasSubstance high = isomer(table, 22L);
        GasGrid grid = gridWithBoth(low, high, false);
        double lowPartial = grid.partialPressureAt(0, 0, 0, low);
        double highPartial = grid.partialPressureAt(0, 0, 0, high);
        assertEquals(10.0, highPartial / lowPartial, 1.0e-12);
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        double taken = grid.absorb(0.5, 0.5, 0.5, 1.0, low.formula(), 0.5, collected);
        assertEquals(0.5, taken, 1.0e-12);
        assertEquals(1, collected.size());
        GasSubstance selected = collected.keySet().iterator().next();
        assertEquals(Optional.of(11L), selected.identity().structureHash());
        assertEquals(0.5, collected.get(selected), 1.0e-12);
        assertFalse(grid.nodeAt(0, 0, 0).parts().containsKey(low));
        assertEquals(HIGH_MOLES, grid.nodeAt(0, 0, 0).parts().get(high).moles(), 1.0e-12);
        System.out.println("H1WbD24 | formula-absorb | lowP=" + lowPartial
                + " | highP=" + highPartial + " | request=0.5"
                + " | selectedHash=" + selected.identity().structureHash().orElseThrow()
                + " | remaining11=0.0 | remaining22="
                + grid.nodeAt(0, 0, 0).parts().get(high).moles()
                + " | rule=identityStringOrderNotPartialPressure");
    }

    @Test
    void identityAbsorbSelectsRequestedStructureEvenWithLowerPressureIsomer() {
        ElementTable table = table();
        GasSubstance low = isomer(table, 11L);
        GasSubstance high = isomer(table, 22L);
        GasGrid grid = gridWithBoth(low, high, false);
        double lowPartial = grid.partialPressureAt(0, 0, 0, low);
        double highPartial = grid.partialPressureAt(0, 0, 0, high);
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        double taken = grid.absorbIdentity(0.5, 0.5, 0.5, 1.0, high.identity(), 0.5, collected);
        assertEquals(0.5, taken, 1.0e-12);
        assertEquals(Map.of(high, 0.5), collected);
        assertEquals(LOW_MOLES, grid.nodeAt(0, 0, 0).parts().get(low).moles(), 1.0e-12);
        assertEquals(HIGH_MOLES - 0.5, grid.nodeAt(0, 0, 0).parts().get(high).moles(), 1.0e-12);
        printScenario("identity-absorb", grid, low, high, 22L);
        System.out.println("H1WbD24 | identity-absorb | lowP=" + lowPartial
                + " | highP=" + highPartial + " | requestedHash=22"
                + " | selectedHash=" + collected.keySet().iterator().next()
                .identity().structureHash().orElseThrow()
                + " | remaining11=" + grid.nodeAt(0, 0, 0).parts().get(low).moles()
                + " | remaining22=" + grid.nodeAt(0, 0, 0).parts().get(high).moles());
    }

    @Test
    void supersaturatedIsomerRemainsSeparateInPerSpeciesPressures() {
        ElementTable table = table();
        GasSubstance low = isomer(table, 11L);
        GasSubstance high = isomer(table, 22L);
        double saturation = LiquidVapour.saturationPressure(table, low.formula(), TEMPERATURE);
        assertTrue(Double.isFinite(saturation) && saturation > 0.0);
        double unit = ThermoHolder.get().gasConstant() * TEMPERATURE;
        double lowMoles = saturation * 0.5 / unit;
        double highMoles = saturation * 2.0 / unit;
        GasGrid grid = new GasGrid();
        assertTrue(grid.inject(low, 0.5, 0.5, 0.5, lowMoles, TEMPERATURE));
        assertTrue(grid.inject(high, 0.5, 0.5, 0.5, highMoles, TEMPERATURE));
        Map<GasSubstance, Double> pressures = grid.pressuresBySpecies(0.5, 0.5, 0.5, 1.0);
        double lowPressure = pressures.get(low);
        double highPressure = pressures.get(high);
        assertEquals(saturation * 0.5, lowPressure, 1.0e-9);
        assertEquals(saturation * 2.0, highPressure, 1.0e-9);
        assertEquals(0.0, LiquidVapour.condensationMoles(lowPressure, saturation, 1.0), 1.0e-12);
        assertEquals(1.0, LiquidVapour.condensationMoles(highPressure, saturation, 1.0), 1.0e-12);
        assertEquals(lowPressure + highPressure,
                grid.partialPressure(0.5, 0.5, 0.5, 1.0, low.formula()), 1.0e-9);
        System.out.println("H1WbD24 | supersaturation-window"
                + " | saturation=" + saturation
                + " | n11=" + lowMoles + " | P11=" + lowPressure
                + " | n22=" + highMoles + " | P22=" + highPressure
                + " | condensation11=0.0 | condensation22=1.0");
    }

    @Test
    void savedGasHasNoPressureKeysAndRoundTripRecomputesPartialPressure() {
        ElementTable table = table();
        GasSubstance low = isomer(table, 11L);
        GasSubstance high = isomer(table, 22L);
        GasGrid grid = gridWithBoth(low, high, false);
        GasSavedData data = new GasSavedData();
        data.capture(grid);
        CompoundTag tag = data.save(new CompoundTag(), RegistryAccess.EMPTY);
        assertNoPressureKeys(tag, "root");
        GasSavedData restored = GasSavedData.load(tag, RegistryAccess.EMPTY);
        GasGrid copy = new GasGrid();
        restored.applyTo(copy);
        assertEquals(grid.freeVolumeAt(0, 0, 0), copy.freeVolumeAt(0, 0, 0), 1.0e-12);
        assertEquals(grid.nodeAt(0, 0, 0).temperature(), copy.nodeAt(0, 0, 0).temperature(), 1.0e-12);
        assertEquals(LOW_MOLES, copy.nodeAt(0, 0, 0).parts().get(low).moles(), 1.0e-12);
        assertEquals(HIGH_MOLES, copy.nodeAt(0, 0, 0).parts().get(high).moles(), 1.0e-12);
        assertEquals(grid.partialPressureAt(0, 0, 0, low),
                copy.partialPressureAt(0, 0, 0, low), 1.0e-12);
        assertEquals(grid.partialPressureAt(0, 0, 0, high),
                copy.partialPressureAt(0, 0, 0, high), 1.0e-12);
        assertEquals(grid.partialPressure(0.5, 0.5, 0.5, 1.0, low.formula()),
                copy.partialPressure(0.5, 0.5, 0.5, 1.0, low.formula()), 1.0e-12);
        System.out.println("H1WbD24 | saved-roundtrip | pressureKeysPresent=false"
                + " | n11=" + copy.nodeAt(0, 0, 0).parts().get(low).moles()
                + " | n22=" + copy.nodeAt(0, 0, 0).parts().get(high).moles()
                + " | P11=" + copy.partialPressureAt(0, 0, 0, low)
                + " | P22=" + copy.partialPressureAt(0, 0, 0, high));
    }
}
