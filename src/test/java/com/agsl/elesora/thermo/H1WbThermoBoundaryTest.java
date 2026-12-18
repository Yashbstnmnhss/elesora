package com.agsl.elesora.thermo;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.container.Boundary;
import com.agsl.elesora.container.ThermalBoundary;
import com.agsl.elesora.container.ThermoSystem;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasRulesHolder;
import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class H1WbThermoBoundaryTest {
    private static final double TEMPERATURE = 300.0;
    private static final double HANDBOOK_R = 0.012;
    private static final double HANDBOOK_RT = 3.6;

    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "X", "x", 1, 2.0, 3.0, 4.0, 5.0,
                List.of(), false);
        Element second = new Element(1, 1, 2, "Y", "y", 2, 3.0, 4.0, 5.0, 6.0,
                List.of(), false);
        return new ElementTable(0L, List.of(first, second));
    }

    private static GasSubstance substance(ElementTable table, String formula) {
        return GasSubstance.of(table, GasFormula.parse(table, formula));
    }

    private static GasSubstance isomer(ElementTable table, long hash) {
        List<ElementCount> counts = List.of(new ElementCount(0, 2));
        GasSubstance view = GasSubstance.of(table, counts);
        return new GasSubstance(new SpeciesIdentity(counts, Optional.of(hash)),
                view.formula(), view.color(), view.density());
    }

    private static GasGrid withVolume(ElementTable table, double volume) {
        GasGrid grid = new GasGrid();
        assertTrue(grid.inject(substance(table, "X2"), 0.5, 0.5, 0.5, 2.0, TEMPERATURE));
        grid.tick(TEMPERATURE, (a, b, c, d, e, f) -> 0.0, (x, y, z) -> volume);
        return grid;
    }

    private static double mixWeight(ThermoRules rules) {
        return rules.entropyTerms().stream()
                .filter(term -> "mix".equals(term.id()))
                .mapToDouble(EnergyTerm::weight)
                .findFirst()
                .orElse(0.0);
    }

    private static double closedMixingEntropy(ThermoRules rules, double... fractions) {
        double total = 0.0;
        for (double fraction : fractions) {
            total += fraction;
        }
        double terms = 0.0;
        for (double fraction : fractions) {
            double share = fraction / total;
            if (share > 0.0) {
                terms -= share * Math.log(share);
            }
        }
        return Math.round(terms * rules.gasConstant() * mixWeight(rules) * 100.0) / 100.0;
    }

    @Test
    void sealedThermoSystemPressureMatchesHandCalculation() {
        ThermoRules rules = ThermoRulesFixture.RULES;
        assertEquals(HANDBOOK_R, rules.gasConstant(), 0.0);
        ThermoSystem system = new ThermoSystem(Boundary.SEALED, ThermalBoundary.INSULATING,
                TEMPERATURE, 1.0, 16);
        assertEquals(0.0, system.pressure(), 0.0);
        system.add("gas-a", 8);
        assertEquals(1.8, system.pressure(), 1.0e-9);
        system.add("gas-a", 8);
        assertEquals(3.6, system.pressure(), 1.0e-9);
        assertEquals(16 * HANDBOOK_R * TEMPERATURE / 16, system.pressure(), 1.0e-9);
        ThermoSystem open = new ThermoSystem(Boundary.OPEN, ThermalBoundary.INSULATING,
                TEMPERATURE, 1.0, 16);
        open.add("gas-a", 8);
        assertEquals(1.0, open.pressure(), 0.0);
    }

    @Test
    void gasGridPressureBoundariesMatchHandCalculationAndRejectInvalidInputs() {
        ElementTable table = table();
        GasSubstance x2 = substance(table, "X2");
        assertEquals(2.0 * HANDBOOK_RT, 2.0 * HANDBOOK_R * TEMPERATURE, 1.0e-12);
        GasGrid baseline = new GasGrid();
        assertTrue(baseline.inject(x2, 0.5, 0.5, 0.5, 2.0, TEMPERATURE));
        GasGrid.Node node = baseline.nodeAt(0, 0, 0);
        assertNotNull(node);
        assertEquals(1.0, baseline.freeVolumeAt(0, 0, 0), 0.0);
        assertEquals(7.2, 2.0 * HANDBOOK_R * TEMPERATURE / 1.0, 1.0e-12);
        assertEquals(7.2, baseline.pressureAt(0.5, 0.5, 0.5), 1.0e-9);
        assertEquals(7.2, baseline.partialPressureAt(0, 0, 0, x2), 1.0e-9);
        assertEquals(7.2, baseline.pressureOf(node), 1.0e-9);

        GasGrid doubledMoles = new GasGrid();
        assertTrue(doubledMoles.inject(x2, 0.5, 0.5, 0.5, 4.0, TEMPERATURE));
        assertEquals(14.4, doubledMoles.pressureAt(0.5, 0.5, 0.5), 1.0e-9);

        GasGrid doubledTemperature = new GasGrid();
        assertTrue(doubledTemperature.inject(x2, 0.5, 0.5, 0.5, 2.0, 600.0));
        assertEquals(14.4, doubledTemperature.pressureAt(0.5, 0.5, 0.5), 1.0e-9);

        GasGrid halfVolume = withVolume(table, 0.5);
        assertEquals(0.5, halfVolume.freeVolumeAt(0, 0, 0), 0.0);
        assertEquals(14.4, halfVolume.pressureAt(0.5, 0.5, 0.5), 1.0e-9);

        double minVolume = GasRulesHolder.get().minFreeVolume();
        assertEquals(0.02, minVolume, 0.0);
        GasGrid clampedSmall = withVolume(table, 0.001);
        assertEquals(minVolume, clampedSmall.freeVolumeAt(0, 0, 0), 0.0);
        assertEquals(2.0 * HANDBOOK_R * TEMPERATURE / minVolume,
                clampedSmall.pressureAt(0.5, 0.5, 0.5), 1.0e-6);
        GasGrid clampedLarge = withVolume(table, 2.0);
        assertEquals(1.0, clampedLarge.freeVolumeAt(0, 0, 0), 0.0);
        assertEquals(7.2, clampedLarge.pressureAt(0.5, 0.5, 0.5), 1.0e-9);

        GasGrid invalid = new GasGrid();
        assertFalse(invalid.inject(x2, 0.0, 0.0, 0.0, 0.0, TEMPERATURE));
        assertFalse(invalid.inject(x2, 0.0, 0.0, 0.0, -1.0, TEMPERATURE));
        assertFalse(invalid.inject(x2, 0.0, 0.0, 0.0, Double.NaN, TEMPERATURE));
        assertFalse(invalid.inject(x2, 0.0, 0.0, 0.0, 1.0, 0.0));
        assertFalse(invalid.inject(x2, 0.0, 0.0, 0.0, 1.0, -10.0));
        assertFalse(invalid.inject(x2, 0.0, 0.0, 0.0, 1.0, Double.NaN));
        assertNull(invalid.nodeAt(0, 0, 0));
        assertEquals(0, invalid.size());
    }

    @Test
    void derivedPressureIsNotStoredInNodeOrSavedData() {
        ElementTable table = table();
        GasGrid grid = new GasGrid();
        assertTrue(grid.inject(substance(table, "X2"), 0.5, 0.5, 0.5, 2.0, TEMPERATURE));
        assertTrue(grid.inject(substance(table, "Y2"), 0.5, 0.5, 0.5, 3.0, TEMPERATURE));
        Set<String> nodeFields = Arrays.stream(GasGrid.Node.class.getRecordComponents())
                .map(component -> component.getName())
                .collect(Collectors.toSet());
        assertFalse(nodeFields.contains("pressure"));
        assertFalse(nodeFields.contains("partialPressure"));
        GasSavedData saved = new GasSavedData();
        saved.capture(grid);
        CompoundTag tag = saved.save(new CompoundTag(), null);
        ListTag nodes = tag.getList("nodes", Tag.TAG_COMPOUND);
        assertEquals(1, nodes.size());
        CompoundTag node = nodes.getCompound(0);
        assertTrue(node.contains("amount"));
        assertTrue(node.contains("temperature"));
        assertFalse(node.contains("pressure"));
        assertFalse(node.contains("partialPressure"));
        ListTag parts = node.getList("parts", Tag.TAG_COMPOUND);
        assertEquals(2, parts.size());
        for (int i = 0; i < parts.size(); i++) {
            CompoundTag part = parts.getCompound(i);
            assertTrue(part.contains("moles"));
            assertFalse(part.contains("pressure"));
            assertFalse(part.contains("partialPressure"));
        }
    }

    @Test
    void partialPressuresAddUpPerIdentityAndMatchTotalPressure() {
        ElementTable table = table();
        GasSubstance x2 = substance(table, "X2");
        GasSubstance y2 = substance(table, "Y2");
        GasGrid grid = new GasGrid();
        assertTrue(grid.inject(x2, 0.5, 0.5, 0.5, 2.0, TEMPERATURE));
        assertTrue(grid.inject(y2, 0.5, 0.5, 0.5, 3.0, TEMPERATURE));
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        assertNotNull(node);
        assertEquals(2, node.parts().size());
        assertEquals(2.0, node.parts().get(x2).moles(), 0.0);
        assertEquals(3.0, node.parts().get(y2).moles(), 0.0);
        double pX = grid.partialPressureAt(0, 0, 0, x2);
        double pY = grid.partialPressureAt(0, 0, 0, y2);
        assertEquals(7.2, pX, 1.0e-9);
        assertEquals(10.8, pY, 1.0e-9);
        assertEquals(2.0 * HANDBOOK_R * TEMPERATURE, pX, 1.0e-9);
        assertEquals(3.0 * HANDBOOK_R * TEMPERATURE, pY, 1.0e-9);
        Map<GasSubstance, Double> bySpecies = grid.pressuresBySpecies(0.5, 0.5, 0.5, 1.0);
        assertEquals(2, bySpecies.size());
        assertEquals(pX, bySpecies.get(x2), 1.0e-9);
        assertEquals(pY, bySpecies.get(y2), 1.0e-9);
        double summed = 0.0;
        for (double value : bySpecies.values()) {
            summed += value;
        }
        assertEquals(pX + pY, summed, 1.0e-9);
        double total = grid.pressureOf(node);
        assertEquals(5.0 * HANDBOOK_R * TEMPERATURE, total, 1.0e-9);
        assertEquals(18.0, total, 1.0e-9);
        assertEquals(summed, total, 1.0e-9);
        assertEquals(total, grid.pressureAt(0.5, 0.5, 0.5), 1.0e-9);
        assertEquals(pX, grid.partialPressure(0.5, 0.5, 0.5, 1.0, x2.formula()), 1.0e-9);
        assertEquals(pY, grid.partialPressure(0.5, 0.5, 0.5, 1.0, y2.formula()), 1.0e-9);
    }

    @Test
    void componentInputOrderAndSameIdentityMergeAreDeterministic() {
        ElementTable table = table();
        GasSubstance x2 = substance(table, "X2");
        GasSubstance y2 = substance(table, "Y2");
        GasGrid forward = new GasGrid();
        assertTrue(forward.inject(x2, 0.5, 0.5, 0.5, 2.0, TEMPERATURE));
        assertTrue(forward.inject(y2, 0.5, 0.5, 0.5, 3.0, TEMPERATURE));
        GasGrid reverse = new GasGrid();
        assertTrue(reverse.inject(y2, 0.5, 0.5, 0.5, 3.0, TEMPERATURE));
        assertTrue(reverse.inject(x2, 0.5, 0.5, 0.5, 2.0, TEMPERATURE));
        assertEquals(forward.nodeAt(0, 0, 0).parts(), reverse.nodeAt(0, 0, 0).parts());
        assertEquals(forward.nodeAt(0, 0, 0).amount(), reverse.nodeAt(0, 0, 0).amount(), 0.0);
        assertEquals(forward.nodeAt(0, 0, 0).temperature(),
                reverse.nodeAt(0, 0, 0).temperature(), 0.0);
        assertEquals(forward.pressureAt(0.5, 0.5, 0.5),
                reverse.pressureAt(0.5, 0.5, 0.5), 0.0);
        assertEquals(forward.partialPressureAt(0, 0, 0, x2),
                reverse.partialPressureAt(0, 0, 0, x2), 0.0);
        assertEquals(forward.partialPressureAt(0, 0, 0, y2),
                reverse.partialPressureAt(0, 0, 0, y2), 0.0);

        GasGrid single = new GasGrid();
        assertTrue(single.inject(x2, 0.5, 0.5, 0.5, 5.0, TEMPERATURE));
        GasGrid split = new GasGrid();
        assertTrue(split.inject(x2, 0.5, 0.5, 0.5, 2.0, TEMPERATURE));
        assertTrue(split.inject(x2, 0.5, 0.5, 0.5, 3.0, TEMPERATURE));
        assertEquals(1, split.nodeAt(0, 0, 0).parts().size());
        assertEquals(5.0, split.nodeAt(0, 0, 0).parts().get(x2).moles(), 0.0);
        assertEquals(1.0, split.nodeAt(0, 0, 0).parts().get(x2).volume(), 0.0);
        assertEquals(single.nodeAt(0, 0, 0).parts(), split.nodeAt(0, 0, 0).parts());
        assertEquals(single.pressureAt(0.5, 0.5, 0.5),
                split.pressureAt(0.5, 0.5, 0.5), 0.0);
        assertEquals(18.0, split.pressureAt(0.5, 0.5, 0.5), 1.0e-9);

        SpeciesIdentity identity = new SpeciesIdentity(GasFormula.parse(table, "X2"), Optional.empty());
        GasSubstance viewA = new GasSubstance(identity, "X2", 0x112233, 0.5);
        GasSubstance viewB = new GasSubstance(identity, "X2-alias", 0x445566, 0.8);
        assertEquals(viewA, viewB);
        GasGrid alias = new GasGrid();
        assertTrue(alias.inject(viewA, 0.5, 0.5, 0.5, 2.0, TEMPERATURE));
        assertTrue(alias.inject(viewB, 0.5, 0.5, 0.5, 3.0, TEMPERATURE));
        assertEquals(1, alias.nodeAt(0, 0, 0).parts().size());
        GasParcel merged = alias.nodeAt(0, 0, 0).parts().values().iterator().next();
        assertEquals(5.0, merged.moles(), 0.0);
        assertEquals(1.0, merged.volume(), 0.0);
        assertEquals(18.0, alias.pressureAt(0.5, 0.5, 0.5), 1.0e-9);
    }

    @Test
    void sameFormulaDifferentStructureKeepsIdentityPressureAndAggregatedFormulaView() {
        ElementTable table = table();
        GasSubstance left = isomer(table, 11L);
        GasSubstance right = isomer(table, 22L);
        assertEquals(left.counts(), right.counts());
        assertEquals(left.formula(), right.formula());
        GasGrid grid = new GasGrid();
        assertTrue(grid.inject(left, 0.5, 0.5, 0.5, 0.5, TEMPERATURE));
        assertTrue(grid.inject(right, 0.5, 0.5, 0.5, 5.0, TEMPERATURE));
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        assertNotNull(node);
        assertEquals(2, node.parts().size());
        double pLeft = grid.partialPressureAt(0, 0, 0, left);
        double pRight = grid.partialPressureAt(0, 0, 0, right);
        assertEquals(1.8, pLeft, 1.0e-9);
        assertEquals(18.0, pRight, 1.0e-9);
        assertEquals(0.5 * HANDBOOK_R * TEMPERATURE, pLeft, 1.0e-9);
        assertEquals(5.0 * HANDBOOK_R * TEMPERATURE, pRight, 1.0e-9);
        assertEquals(19.8, pLeft + pRight, 1.0e-9);
        Map<GasSubstance, Double> bySpecies = grid.pressuresBySpecies(0.5, 0.5, 0.5, 1.0);
        assertEquals(2, bySpecies.size());
        assertEquals(pLeft, bySpecies.get(left), 1.0e-9);
        assertEquals(pRight, bySpecies.get(right), 1.0e-9);
        assertEquals(pLeft + pRight, grid.pressureOf(node), 1.0e-9);
        assertEquals(pLeft + pRight,
                grid.partialPressure(0.5, 0.5, 0.5, 1.0, left.formula()), 1.0e-9);
        Map<GasSubstance, Double> collected = new LinkedHashMap<>();
        double taken = grid.absorb(0.5, 0.5, 0.5, 1.0, left.formula(), 0.5, collected);
        assertEquals(0.5, taken, 1.0e-9);
        assertEquals(1, collected.size());
        assertEquals(Optional.of(11L),
                collected.keySet().iterator().next().identity().structureHash());
    }

    @Test
    void mixingEntropyEmptyPureAndZeroFractionCasesAreFiniteZeros() {
        ThermoRules rules = ThermoRulesFixture.RULES;
        assertEquals(0.0, FreeEnergy.mixingEntropy(null, rules), 0.0);
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of(), rules), 0.0);
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of("a", 1.0), rules), 0.0);
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of("a", 1.0, "b", 0.0), rules), 0.0);
        assertEquals(0.0, FreeEnergy.mixingEntropy(Map.of("a", 0.0, "b", 0.0), rules), 0.0);
        assertEquals(0.0, FreeEnergy.mixingGibbs(Map.of(), rules.standardTemperature(), rules), 0.0);
        assertEquals(0.0, FreeEnergy.mixingGibbs(Map.of("a", 1.0), rules.standardTemperature(), rules), 0.0);
        assertTrue(Double.isFinite(FreeEnergy.mixingEntropy(Map.of("a", 0.0, "b", 0.0), rules)));
    }

    @Test
    void mixingEntropyDefinedMixturesFollowExistingDatapackRules() {
        ThermoRules rules = ThermoRulesFixture.RULES;
        assertEquals(HANDBOOK_R, rules.gasConstant(), 0.0);
        assertEquals(1.0, mixWeight(rules), 0.0);
        assertEquals(0.6931471805599453 * HANDBOOK_R, Math.log(2.0) * HANDBOOK_R, 1.0e-15);
        Map<String, Double> equimolar = Map.of("a", 0.5, "b", 0.5);
        double equimolarEntropy = FreeEnergy.mixingEntropy(equimolar, rules);
        assertEquals(0.01, equimolarEntropy, 0.0);
        assertEquals(closedMixingEntropy(rules, 0.5, 0.5), equimolarEntropy, 0.0);
        assertTrue(Double.isFinite(equimolarEntropy));

        Map<String, Double> skewed = Map.of("a", 0.1, "b", 0.9);
        double skewedEntropy = FreeEnergy.mixingEntropy(skewed, rules);
        assertEquals(closedMixingEntropy(rules, 0.1, 0.9), skewedEntropy, 0.0);
        assertEquals(0.0, skewedEntropy, 0.0);
        assertTrue(Double.isFinite(skewedEntropy));

        Map<String, Double> ternary = new LinkedHashMap<>();
        ternary.put("a", 0.2);
        ternary.put("b", 0.3);
        ternary.put("c", 0.5);
        Map<String, Double> ternaryReordered = new LinkedHashMap<>();
        ternaryReordered.put("c", 0.5);
        ternaryReordered.put("a", 0.2);
        ternaryReordered.put("b", 0.3);
        double ternaryEntropy = FreeEnergy.mixingEntropy(ternary, rules);
        assertEquals(closedMixingEntropy(rules, 0.2, 0.3, 0.5), ternaryEntropy, 0.0);
        assertEquals(ternaryEntropy, FreeEnergy.mixingEntropy(ternaryReordered, rules), 0.0);
        assertTrue(Double.isFinite(ternaryEntropy));

        Map<String, Double> unnormalized = Map.of("a", 0.25, "b", 0.25);
        assertEquals(equimolarEntropy, FreeEnergy.mixingEntropy(unnormalized, rules), 0.0);
        double cold = FreeEnergy.mixingGibbs(equimolar, 200.0, rules);
        double hot = FreeEnergy.mixingGibbs(equimolar, 400.0, rules);
        assertTrue(cold < 0.0);
        assertTrue(hot < cold);
        assertTrue(Double.isFinite(cold));
        assertTrue(Double.isFinite(hot));
    }
}
