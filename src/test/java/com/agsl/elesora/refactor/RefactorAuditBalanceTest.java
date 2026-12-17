package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorAuditBalanceTest {
    private static final double TOL = 1.0e-9;

    private enum Evidence { SUFFICIENT, INSUFFICIENT }

    private record ElementKey(int element, int variant) implements Comparable<ElementKey> {
        @Override
        public int compareTo(ElementKey other) {
            int byElement = Integer.compare(element, other.element);
            return byElement != 0 ? byElement : Integer.compare(variant, other.variant);
        }
    }

    private record BalanceTable(
            double beforeTotalMoles,
            double afterTotalMoles,
            double beforeEnvironmentMoles,
            double afterEnvironmentMoles,
            boolean totalQuickCheckPassed,
            boolean speciesEqual,
            boolean elementsEqual,
            Evidence evidence) {

        boolean conservationEstablished() {
            return evidence == Evidence.SUFFICIENT && elementsEqual;
        }

        static BalanceTable of(ContentCell before, ContentCell after,
                               ContentLedger.Audit beforeAudit, ContentLedger.Audit afterAudit,
                               boolean environmentCompositionKnown) {
            double beforeTotal = beforeAudit.totalMoles();
            double afterTotal = afterAudit.totalMoles();
            double envBefore = beforeAudit.environmentMoles();
            double envAfter = afterAudit.environmentMoles();
            boolean envInvolved = Math.abs(envBefore) > TOL || Math.abs(envAfter) > TOL;
            Evidence evidence = envInvolved && !environmentCompositionKnown
                    ? Evidence.INSUFFICIENT : Evidence.SUFFICIENT;
            return new BalanceTable(beforeTotal, afterTotal, envBefore, envAfter,
                    beforeAudit.balanced(afterTotal, TOL),
                    mapsClose(speciesTally(before.moles()), speciesTally(after.moles())),
                    mapsClose(elementTally(before.moles()), elementTally(after.moles())),
                    evidence);
        }
    }

    private static Map<String, Double> speciesTally(Map<CompositionData, Double> moles) {
        Map<String, Double> tally = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            tally.merge(entry.getKey().canonicalKey(), entry.getValue(), Double::sum);
        }
        return tally;
    }

    private static Map<ElementKey, Double> elementTally(Map<CompositionData, Double> moles) {
        Map<ElementKey, Double> tally = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            for (ElementCount count : entry.getKey().counts()) {
                ElementKey key = new ElementKey(count.elementIndex(), count.variantId());
                tally.merge(key, count.count() * entry.getValue(), Double::sum);
            }
        }
        return tally;
    }

    private static boolean mapsClose(Map<?, Double> left, Map<?, Double> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (Map.Entry<?, Double> entry : left.entrySet()) {
            Double other = right.get(entry.getKey());
            if (other == null || Math.abs(other - entry.getValue()) > TOL) {
                return false;
            }
        }
        return true;
    }

    private static ContentLedger.Audit audit(double fieldMoles, int fieldCells,
                                             double environmentMoles, double environmentVolume) {
        return new ContentLedger.Audit(fieldMoles, 0.0, 0.0, environmentMoles,
                environmentVolume, fieldCells, 0);
    }

    private static CompositionData species(String formula, ElementCount... counts) {
        return new CompositionData(formula, List.of(counts));
    }

    @Test
    void auditEntryIsScalarOnly() {
        for (RecordComponent component : ContentLedger.Audit.class.getRecordComponents()) {
            Class<?> type = component.getType();
            assertTrue(type == double.class || type == int.class,
                    "入口限制: Audit 字段 " + component.getName() + " 仅为 " + type.getSimpleName());
        }
    }

    @Test
    void equalMoleSwapIsDetectedOnlyAtSpeciesLevel() {
        CompositionData a = species("A", new ElementCount(0, 1), new ElementCount(1, 1));
        CompositionData c = species("C", new ElementCount(2, 2));
        CompositionData b = species("B", new ElementCount(0, 1), new ElementCount(1, 1),
                new ElementCount(2, 1));
        CompositionData d = species("D", new ElementCount(2, 1));
        ContentCell before = ContentCell.fromEntries(1.0, List.of(
                new ContentCell.Entry(a, 0.5), new ContentCell.Entry(c, 0.5)), 300.0);
        ContentCell after = ContentCell.fromEntries(1.0, List.of(
                new ContentCell.Entry(b, 0.5), new ContentCell.Entry(d, 0.5)), 300.0);
        BalanceTable table = BalanceTable.of(before, after,
                audit(1.0, 1, 0.0, 0.0), audit(1.0, 1, 0.0, 0.0), true);

        assertEquals(1.0, table.beforeTotalMoles(), TOL);
        assertEquals(1.0, table.afterTotalMoles(), TOL);
        assertTrue(table.totalQuickCheckPassed());
        assertTrue(table.elementsEqual());
        assertFalse(table.speciesEqual());
    }

    @Test
    void reactionChangesTotalMolesButConservesElementsWithVariants() {
        CompositionData a = species("A", new ElementCount(0, ElementCount.MAIN_VARIANT, 1));
        CompositionData b = species("B", new ElementCount(1, 7, 1));
        CompositionData a2b = species("A2B",
                new ElementCount(0, ElementCount.MAIN_VARIANT, 2),
                new ElementCount(1, 7, 1));
        ContentCell before = new ContentCell(1.0, Map.of(a, 2.0, b, 1.0));
        ContentCell after = ContentCell.of(a2b, 1.0, 1.0);
        BalanceTable table = BalanceTable.of(before, after,
                audit(3.0, 2, 0.0, 0.0), audit(1.0, 1, 0.0, 0.0), true);

        assertEquals(3.0, table.beforeTotalMoles(), TOL);
        assertEquals(1.0, table.afterTotalMoles(), TOL);
        assertFalse(table.totalQuickCheckPassed());
        assertTrue(table.elementsEqual());
        assertTrue(table.conservationEstablished());
        Map<ElementKey, Double> expectedTally = Map.of(
                new ElementKey(0, ElementCount.MAIN_VARIANT), 2.0,
                new ElementKey(1, 7), 1.0);
        assertTrue(mapsClose(expectedTally, elementTally(before.moles())));
        assertTrue(mapsClose(expectedTally, elementTally(after.moles())));
    }

    @Test
    void environmentWithoutCompositionIsInsufficientEvidence() {
        CompositionData a = species("A", new ElementCount(0, 1));
        ContentCell before = ContentCell.of(a, 1.0, 1.0);
        ContentCell after = ContentCell.of(a, 1.0, 1.0);
        BalanceTable table = BalanceTable.of(before, after,
                audit(1.0, 1, 2.0, 0.5), audit(1.0, 1, 2.0, 0.5), false);

        assertEquals(2.0, table.beforeEnvironmentMoles(), TOL);
        assertEquals(2.0, table.afterEnvironmentMoles(), TOL);
        assertTrue(table.totalQuickCheckPassed());
        assertEquals(Evidence.INSUFFICIENT, table.evidence());
        assertFalse(table.conservationEstablished());
    }
}
