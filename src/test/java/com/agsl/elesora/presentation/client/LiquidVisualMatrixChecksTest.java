package com.agsl.elesora.presentation.client;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableGenerator;
import com.agsl.elesora.substance.element.MarkovNames;
import com.agsl.elesora.substance.element.PeriodicLaw;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidVisualMatrixChecksTest {
    private static ElementTable table() {
        return ElementTableGenerator.generate(1234L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT);
    }

    private static LiquidVisualMatrixPlan.CellView view(double volume,
                                                      List<LiquidVisualMatrixPlan.Species> species,
                                                      List<LiquidVisualMatrixPlan.Layer> layers) {
        return new LiquidVisualMatrixPlan.CellView(0, 0, 0, "minecraft:content_display",
                volume, 300.0, species, layers);
    }

    private static LiquidVisualMatrixChecks.Snapshot snapshot(int offset, ContentCell cell,
                                                              LiquidVisualMatrixPlan.CellView view) {
        return new LiquidVisualMatrixChecks.Snapshot(offset, cell, List.of(view));
    }

    private static LiquidVisualMatrixPlan.Assertion assertion(
            LiquidVisualMatrixChecks.Result result, String name) {
        return result.assertions().stream()
                .filter(assertion -> assertion.name().equals(name))
                .findFirst().orElseThrow();
    }

    @Test
    void unchangedTickPassesConservationAndLayerSanity() {
        ElementTable table = table();
        CompositionData species = LiquidVisualMatrixSpecies.choose(table).immiscibleA();
        assertNotNull(species);
        ContentCell cell = new ContentCell(1.0, Map.of(species, 1.0));
        LiquidVisualMatrixPlan.CellView view = view(1.0,
                List.of(new LiquidVisualMatrixPlan.Species(species.formula(), 1.0)),
                List.of(new LiquidVisualMatrixPlan.Layer("112233", 1.0, 1.0)));
        LiquidVisualMatrixChecks.Sequence sequence = new LiquidVisualMatrixChecks.Sequence(
                table, LiquidVisualMatrixPlan.Sample.A_IMMISCIBLE,
                LiquidVisualMatrixPlan.Case.SETTLED, null, null);
        sequence.next(snapshot(0, cell, view));
        LiquidVisualMatrixChecks.Result result = sequence.next(snapshot(1, cell, view));
        assertTrue(assertion(result, "conservation").pass());
        assertTrue(assertion(result, "layer_sanity").pass());
        assertEquals(0.0, result.delta().volume());
        assertEquals(0.0, result.delta().moles());
        assertEquals("", result.anomaly());
    }

    @Test
    void layersWithoutSpeciesFailLayerSanity() {
        ElementTable table = table();
        CompositionData species = LiquidVisualMatrixSpecies.choose(table).immiscibleA();
        ContentCell cell = new ContentCell(1.0, Map.of(species, 1.0));
        LiquidVisualMatrixPlan.CellView view = view(0.5, List.of(),
                List.of(new LiquidVisualMatrixPlan.Layer("112233", 0.5, 1.0)));
        LiquidVisualMatrixChecks.Sequence sequence = new LiquidVisualMatrixChecks.Sequence(
                table, LiquidVisualMatrixPlan.Sample.A_IMMISCIBLE,
                LiquidVisualMatrixPlan.Case.SETTLED, null, null);
        LiquidVisualMatrixChecks.Result result = sequence.next(snapshot(0, cell, view));
        assertFalse(assertion(result, "layer_sanity").pass());
    }

    @Test
    void molesWithoutVolumeFailLayerSanity() {
        ElementTable table = table();
        CompositionData species = LiquidVisualMatrixSpecies.choose(table).immiscibleA();
        ContentCell cell = new ContentCell(1.0, Map.of(species, 1.0));
        LiquidVisualMatrixPlan.CellView view = view(0.0,
                List.of(new LiquidVisualMatrixPlan.Species(species.formula(), 1.0)), List.of());
        LiquidVisualMatrixChecks.Sequence sequence = new LiquidVisualMatrixChecks.Sequence(
                table, LiquidVisualMatrixPlan.Sample.A_IMMISCIBLE,
                LiquidVisualMatrixPlan.Case.SETTLED, null, null);
        LiquidVisualMatrixChecks.Result result = sequence.next(snapshot(0, cell, view));
        assertFalse(assertion(result, "layer_sanity").pass());
    }

    @Test
    void chainSampleKeepsACInDifferentLayers() {
        ElementTable table = table();
        LiquidVisualMatrixSpecies.Selection selection =
                LiquidVisualMatrixSpecies.choose(table);
        assertNotNull(selection.chainA());
        assertNotNull(selection.chainC());
        ContentCell cell = new ContentCell(1.0, Map.of(
                selection.chainA(), 1.0, selection.chainB(), 1.0, selection.chainC(), 1.0));
        LiquidVisualMatrixPlan.CellView view = view(1.0, List.of(
                new LiquidVisualMatrixPlan.Species(selection.chainA().formula(), 1.0),
                new LiquidVisualMatrixPlan.Species(selection.chainB().formula(), 1.0),
                new LiquidVisualMatrixPlan.Species(selection.chainC().formula(), 1.0)), List.of());
        LiquidVisualMatrixChecks.Sequence sequence = new LiquidVisualMatrixChecks.Sequence(
                table, LiquidVisualMatrixPlan.Sample.B_CHAIN,
                LiquidVisualMatrixPlan.Case.SETTLED, selection.chainA(), selection.chainC());
        LiquidVisualMatrixChecks.Result result = sequence.next(snapshot(0, cell, view));
        LiquidVisualMatrixPlan.Assertion chain = assertion(result, "miscibility_chain");
        assertFalse(chain.skipped());
        assertTrue(chain.pass(), chain.actual());
    }

    @Test
    void creationIsFlaggedByConservation() {
        ElementTable table = table();
        CompositionData species = LiquidVisualMatrixSpecies.choose(table).immiscibleA();
        ContentCell cell = new ContentCell(1.0, Map.of(species, 1.0));
        LiquidVisualMatrixPlan.CellView small = view(1.0,
                List.of(new LiquidVisualMatrixPlan.Species(species.formula(), 1.0)), List.of());
        LiquidVisualMatrixPlan.CellView big = view(2.0,
                List.of(new LiquidVisualMatrixPlan.Species(species.formula(), 2.0)), List.of());
        LiquidVisualMatrixChecks.Sequence sequence = new LiquidVisualMatrixChecks.Sequence(
                table, LiquidVisualMatrixPlan.Sample.A_IMMISCIBLE,
                LiquidVisualMatrixPlan.Case.SETTLED, null, null);
        sequence.next(snapshot(0, cell, small));
        LiquidVisualMatrixChecks.Result result = sequence.next(snapshot(1, cell, big));
        assertFalse(assertion(result, "conservation").pass());
        assertEquals(1.0, result.delta().volume(), 1.0e-9);
        assertEquals(1.0, result.delta().moles(), 1.0e-9);
    }

    @Test
    void zeroRunThenJumpIsAnAnomaly() {
        ElementTable table = table();
        CompositionData species = LiquidVisualMatrixSpecies.choose(table).immiscibleA();
        ContentCell cell = new ContentCell(1.0, Map.of(species, 1.0));
        LiquidVisualMatrixPlan.CellView steady = view(1.0,
                List.of(new LiquidVisualMatrixPlan.Species(species.formula(), 1.0)), List.of());
        LiquidVisualMatrixPlan.CellView jump = view(2.0,
                List.of(new LiquidVisualMatrixPlan.Species(species.formula(), 2.0)), List.of());
        LiquidVisualMatrixChecks.Sequence sequence = new LiquidVisualMatrixChecks.Sequence(
                table, LiquidVisualMatrixPlan.Sample.A_IMMISCIBLE,
                LiquidVisualMatrixPlan.Case.SETTLED, null, null);
        for (int offset = 0; offset < 4; offset++) {
            sequence.next(snapshot(offset, cell, steady));
        }
        LiquidVisualMatrixChecks.Result result = sequence.next(snapshot(4, cell, jump));
        assertTrue(result.anomaly().contains("jump after"), result.anomaly());
    }

    @Test
    void reactionCheckIsSkippedWithoutAnAnchor() {
        ElementTable table = table();
        CompositionData species = LiquidVisualMatrixSpecies.choose(table).immiscibleA();
        ContentCell cell = new ContentCell(1.0, Map.of(species, 1.0));
        LiquidVisualMatrixPlan.CellView view = view(1.0,
                List.of(new LiquidVisualMatrixPlan.Species(species.formula(), 1.0)), List.of());
        LiquidVisualMatrixChecks.Sequence sequence = new LiquidVisualMatrixChecks.Sequence(
                table, LiquidVisualMatrixPlan.Sample.A_IMMISCIBLE,
                LiquidVisualMatrixPlan.Case.SETTLED, null, null);
        sequence.next(snapshot(0, cell, view));
        LiquidVisualMatrixChecks.Result result = sequence.next(snapshot(1, cell, view));
        assertTrue(assertion(result, "reaction_progress").skipped());
    }
}
