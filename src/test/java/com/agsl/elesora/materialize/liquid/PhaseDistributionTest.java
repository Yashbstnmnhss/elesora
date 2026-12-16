package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhaseDistributionTest {
    private static final ExtractionRules ORIGINAL = ExtractionRules.Holder.get();

    @AfterEach
    void restore() {
        ExtractionRules.Holder.set(ORIGINAL);
    }

    @Test
    void immiscibleMediaStayInTheirOwnLayersAndOnlySolutePartitions() {
        ElementTable table = polarTable();
        ContentCell cell = cell(table);
        List<PhaseDistribution.Phase> phases = PhaseDistribution.of(table, cell).phases();
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, cell);
        assertEquals(2, phases.size());
        assertEquals(phases.size(), layers.size());
        for (int i = 0; i < phases.size(); i++) {
            Map<CompositionData, Double> amounts = phases.get(i).amounts();
            assertFalse(amounts.containsKey(species(0, 2)) && amounts.containsKey(mixed(1, 2)));
            assertTrue(amounts.containsKey(mixed(0, 1)));
            assertEquals(amounts, layers.get(i).amounts());
            assertEquals(phases.get(i).volume(), layers.get(i).volume(), 1.0e-12);
        }
    }

    @Test
    void immiscibleTraceCannotBeForcedIntoTheOnlyMedium() {
        ElementTable table = polarTable();
        ContentCell cell = new ContentCell(1.0, Map.of(species(0, 2), 99.0, mixed(1, 2), 1.0));
        assertEquals(2, PhaseDistribution.of(table, cell).phases().size());
    }

    @Test
    void neutralPartitionUsesMediumVolumes() {
        ElementTable table = polarTable();
        ExtractionRules.Holder.set(new ExtractionRules(0.2, 0.0, ORIGINAL.equilibriumRatio()));
        CompositionData a = species(0, 2);
        CompositionData b = mixed(1, 2);
        CompositionData solute = mixed(0, 1);
        ContentCell cell = new ContentCell(1.0, Map.of(a, 6.0, b, 3.0, solute, 1.0));
        double volumeA = 6.0 / ContentCell.molesPerVolume(table, a);
        double volumeB = 3.0 / ContentCell.molesPerVolume(table, b);
        var phase = PhaseDistribution.of(table, cell).phases().stream()
                .filter(p -> p.amounts().containsKey(a)).findFirst().orElseThrow();
        assertEquals(volumeA / (volumeA + volumeB), phase.amounts().get(solute), 1.0e-9);
    }

    @Test
    void fractionSplitClosesMolesAndVolume() {
        ElementTable table = polarTable();
        ContentCell cell = cell(table);
        PhaseDistribution.Result result = PhaseDistribution.of(table, cell);
        assertEquals(2, result.phases().size());
        assertEquals(cell.totalMoles(), result.totalMoles(), 1.0e-9);
        assertEquals(cell.volume(), result.totalVolume(), 1.0e-9);
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            assertEquals(entry.getValue(), result.totals().getOrDefault(entry.getKey(), 0.0),
                    1.0e-9);
        }
    }

    @Test
    void soluteIsDistributedAcrossBothPhasesNotAssignedToOne() {
        ElementTable table = polarTable();
        ContentCell cell = cell(table);
        CompositionData solute = mixed(0, 1);
        PhaseDistribution.Result result = PhaseDistribution.of(table, cell);
        double first = result.phases().get(0).amounts().getOrDefault(solute, 0.0);
        double second = result.phases().get(1).amounts().getOrDefault(solute, 0.0);
        assertTrue(first > 1.0e-6 && second > 1.0e-6,
                "solute must occupy both phases: " + first + " / " + second);
    }

    @Test
    void distributionIsDeterministicRegardlessOfInsertionOrder() {
        ElementTable table = polarTable();
        PhaseDistribution.Result forward = PhaseDistribution.of(table, cell(table));
        Map<CompositionData, Double> reversed = new LinkedHashMap<>();
        List<CompositionData> keys = new ArrayList<>(cell(table).moles().keySet());
        for (int index = keys.size() - 1; index >= 0; index--) {
            reversed.put(keys.get(index), cell(table).moles().get(keys.get(index)));
        }
        PhaseDistribution.Result backward = PhaseDistribution.of(table,
                new ContentCell(1.0, reversed, 300.0));
        assertEquals(signature(forward), signature(backward));
        for (int index = 0; index < forward.phases().size(); index++) {
            assertEquals(forward.phases().get(index).volume(),
                    backward.phases().get(index).volume(), 1.0e-12);
            assertEquals(forward.phases().get(index).amounts(),
                    backward.phases().get(index).amounts());
        }
    }

    @Test
    void datapackExponentShiftsTheFraction() {
        ElementTable table = polarTable();
        ContentCell cell = cell(table);
        CompositionData solute = mixed(0, 1);
        double base = PhaseDistribution.of(table, cell).phases().get(0)
                .amounts().getOrDefault(solute, 0.0);
        ExtractionRules.Holder.set(new ExtractionRules(0.2, 2.0,
                ORIGINAL.equilibriumRatio()));
        double sharpened = PhaseDistribution.of(table, cell).phases().get(0)
                .amounts().getOrDefault(solute, 0.0);
        assertFalse(Math.abs(sharpened - base) < 1.0e-6,
                "distribution exponent must change the split: " + base + " / " + sharpened);
    }

    @Test
    void takingAPhaseDebitsExactlyTheTakenAmountsAndVolume() {
        ElementTable table = polarTable();
        ContentCell cell = cell(table);
        PhaseDistribution.Phase takenPhase = PhaseDistribution.of(table, cell).phases().get(0);
        ContentCell remaining = cell.removeFraction(takenPhase.amounts(), takenPhase.volume());
        assertEquals(cell.volume() - takenPhase.volume(), remaining.volume(), 1.0e-12);
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            double expected = entry.getValue() - takenPhase.amounts().getOrDefault(entry.getKey(), 0.0);
            assertEquals(expected, remaining.moles().getOrDefault(entry.getKey(), 0.0), 1.0e-12);
        }
        assertEquals(cell.totalMoles() - takenPhase.moles(), remaining.totalMoles(), 1.0e-12);
    }

    @Test
    void onePhaseCellStaysWhole() {
        ElementTable table = polarTable();
        ContentCell cell = ContentCell.of(mixed(0, 1), 2.0, 1.0);
        PhaseDistribution.Result result = PhaseDistribution.of(table, cell);
        assertEquals(1, result.phases().size());
        assertEquals(cell.volume(), result.totalVolume(), 1.0e-12);
        assertEquals(cell.moles(), result.totals());
    }

    private static String signature(PhaseDistribution.Result result) {
        StringBuilder text = new StringBuilder();
        for (PhaseDistribution.Phase phase : result.phases()) {
            text.append(phase.signature()).append('@').append(phase.volume()).append(';');
        }
        return text.toString();
    }

    private static ContentCell cell(ElementTable table) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        moles.put(species(0, 2), 4.0);
        moles.put(mixed(1, 2), 4.0);
        moles.put(mixed(0, 1), 0.5);
        return new ContentCell(1.0, moles, 300.0);
    }

    private static CompositionData mixed(int first, int second) {
        return new CompositionData("XY", List.of(new ElementCount(first, 1),
                new ElementCount(second, 1)));
    }

    private static CompositionData species(int element, int count) {
        return new CompositionData("X", List.of(new ElementCount(element, count)));
    }

    private static ElementTable polarTable() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 0.0, 2.0, 4, 3.0,
                        List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, atanh(0.4), 2.0, 6, 3.0,
                        List.of(), false),
                new Element(2, 1, 3, "C", "c", 4, atanh(0.8), 2.0, 8, 3.0,
                        List.of(), false)));
    }

    private static double atanh(double value) {
        return 0.5 * Math.log((1.0 + value) / (1.0 - value));
    }
}
