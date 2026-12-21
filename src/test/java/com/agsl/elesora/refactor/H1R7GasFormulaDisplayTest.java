package com.agsl.elesora.refactor;

import com.agsl.elesora.ThermoRulesExtension;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class H1R7GasFormulaDisplayTest {
    private static final String MAIN = "src/main/java/com/agsl/elesora/";

    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "X", "x", 1, 2.0, 3.0, 4.0, 5.0,
                List.of(), false);
        Element second = new Element(1, 1, 2, "Y", "y", 2, 3.0, 4.0, 5.0, 6.0,
                List.of(), false);
        return new ElementTable(7731L, List.of(first, second));
    }

    private static String source(String relative) throws IOException {
        return Files.readString(Path.of(MAIN + relative));
    }

    @Test
    void parseBuildsMainVariantCountsForDisplay() {
        List<ElementCount> parsed = GasFormula.parse(table(), "X2Y3");
        assertEquals(List.of(new ElementCount(0, 0, 2), new ElementCount(1, 0, 3)), parsed);
        assertEquals(2, parsed.size());
        assertEquals(0, parsed.get(0).variantId());
        assertEquals(2, parsed.get(0).count());
        assertEquals(0, parsed.get(1).variantId());
        assertEquals(3, parsed.get(1).count());
        assertTrue(parsed.stream().allMatch(ElementCount::mainVariant));
    }

    @Test
    void formulaRoundTripFromNonPrimaryVariantDropsIdentity() {
        ElementTable table = table();
        GasSubstance variant = GasSubstance.of(table, List.of(new ElementCount(0, 7, 2)));
        assertEquals("X2", variant.formula());
        assertEquals(7, variant.counts().getFirst().variantId());
        List<ElementCount> parsed = GasFormula.parse(table, variant.formula());
        assertEquals(List.of(new ElementCount(0, 0, 2)), parsed);
        assertEquals(0, parsed.getFirst().variantId());
        assertFalse(parsed.stream().anyMatch(count -> count.variantId() == 7),
                "T5-2 counterexample: formula text X2 parses back to main variant, variant 7 is lost");
    }

    @Test
    void displayReadsAndTextParseDoNotWriteBackToGasInventory() {
        ElementTable table = table();
        GasSubstance variant = GasSubstance.of(table, List.of(new ElementCount(0, 7, 2)));
        GasGrid grid = new GasGrid();
        assertTrue(grid.inject(variant, 0.5, 0.5, 0.5, 3.0, 300.0));
        long revisionBefore = CompositionStore.revision();
        Map<ResourceLocation, List<ElementCount>> storeBefore =
                Map.copyOf(CompositionStore.all());
        Map<String, Double> displayed = grid.speciesAt(0.5, 0.5, 0.5, 1.0);
        String dominant = grid.dominantFormula(0.5, 0.5, 0.5, 1.0);
        double pressure = grid.partialPressure(0.5, 0.5, 0.5, 1.0, dominant);
        List<ElementCount> parsed = GasFormula.parse(table, dominant);
        assertEquals(1, displayed.size());
        assertEquals(3.0, displayed.get("X2"), 1.0e-9);
        assertEquals("X2", dominant);
        assertTrue(pressure > 0.0);
        assertEquals(List.of(new ElementCount(0, 0, 2)), parsed);
        assertEquals(3.0, grid.totalMoles(), 1.0e-9);
        GasGrid.Node node = grid.nodeAt(0, 0, 0);
        assertEquals(1, node.parts().size());
        assertTrue(node.parts().containsKey(variant));
        assertEquals(3.0, node.parts().get(variant).moles(), 1.0e-9);
        assertEquals(7, node.parts().keySet().iterator().next().counts().getFirst().variantId());
        assertEquals(revisionBefore, CompositionStore.revision());
        assertEquals(storeBefore, Map.copyOf(CompositionStore.all()));
    }

    @Test
    void callSitesUsingFormulaTextForSelectionPressureAndDebitAreRecorded() throws IOException {
        String gasGrid = source("materialize/gas/engine/GasGrid.java");
        assertTrue(gasGrid.contains("entry.getKey().formula().equals(formula)"));
        assertTrue(gasGrid.contains("totals.merge(entry.getKey().formula(),"));

        String fieldState = source("container/FieldState.java");
        assertTrue(fieldState.contains("gas.inject(table, x, y, z, GasFormula.parse(table, formula), amount, temperature)"));
        assertTrue(fieldState.contains("gas.absorb(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, radius,"));

        String liquidVapour = source("materialize/liquid/LiquidVapour.java");
        assertTrue(liquidVapour.contains("GasFormula.parse(table, formula)"));

        String formThermal = source("materialize/form/FormThermal.java");
        assertTrue(formThermal.contains("String formula = GasSubstance.of(table, material.counts()).formula();"));
        assertTrue(formThermal.contains("counts = GasFormula.parse(table, formula);"));
        assertTrue(formThermal.contains(".getOrDefault(material.formula(), 0.0)"));
        assertTrue(formThermal.contains("absorbGasIdentityExact(pos.getX() + 0.5"),
                "FormThermal must debit deposited gas by identity instead of formula text");

        String formReaction = source("materialize/form/FormReaction.java");
        assertTrue(formReaction.contains("partnerCoefficient(channel.reactants(), partner.formula())"));
        assertTrue(formReaction.contains("partnerCoefficient(channel.products(), partner.formula())"));
        assertTrue(formReaction.contains("partnerCounts = GasFormula.parse(table, formula);"));

        String liquidBlock = source("materialize/liquid/SubstanceLiquidBlockEntity.java");
        assertTrue(liquidBlock.contains("vapor = GasFormula.parse(table, formula);")
                        || liquidBlock.contains("LiquidPhaseChange.split(table, cell,"),
                "SubstanceLiquidBlockEntity must either parse formula text or pass the full identity "
                        + "through LiquidPhaseChange.Transfer");

        String elesora = source("Elesora.java");
        assertTrue(elesora.contains("GasFormula.parse(table, formula)"));
    }
}
