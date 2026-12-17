package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.Boundary;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidReaction;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorReactionSplitTest {
    private static final double EPS = 1.0e-9;

    private static CompositionData a() {
        return new CompositionData("A", List.of(new ElementCount(0, 1)));
    }

    private static CompositionData b() {
        return new CompositionData("B", List.of(new ElementCount(1, 1)));
    }

    private static CompositionData a2b() {
        return new CompositionData("A2B", List.of(new ElementCount(0, 2), new ElementCount(1, 1)));
    }

    private static Map<CompositionData, Integer> twoAToB() {
        return Map.of(a(), -2, b(), -1, a2b(), 1);
    }

    @Test
    void threeMolesAAndTwoMolesBAdvanceAtMostOneAndAHalfMoles() {
        Map<CompositionData, Double> moles = Map.of(a(), 3.0, b(), 2.0);
        Map<CompositionData, Double> full = LiquidReaction.advanceMoles(moles, twoAToB(), 1.0);
        assertEquals(1.5, full.get(a2b()), EPS);
        assertEquals(0.0, full.get(a()), EPS);
        assertEquals(0.5, full.get(b()), EPS);

        Map<CompositionData, Double> capped = LiquidReaction.advanceMoles(moles, twoAToB(), 5.0);
        assertEquals(full, capped);
        assertEquals(1.5, capped.get(a2b()), EPS);
    }

    @Test
    void integerContentsStayCompatibleWithUnitBearingInventory() {
        Map<String, Integer> contents = Map.of("A", 3, "B", 2);
        ReactionEnvironment environment = ReactionEnvironment.fixed(300.0, 1.0, 8.0,
                contents, Boundary.OPEN, "", "");
        assertEquals(contents, environment.contents());

        Map<CompositionData, Double> adapted =
                LiquidReaction.adaptIntegerContents(environment.contents(), List.of(a(), b()));
        assertEquals(Map.of(a(), 3.0, b(), 2.0), adapted);

        Map<CompositionData, Double> viaInteger =
                LiquidReaction.advanceMoles(adapted, twoAToB(), 1.0);
        Map<CompositionData, Double> viaCell =
                LiquidReaction.advanceMoles(Map.of(a(), 3.0, b(), 2.0), twoAToB(), 1.0);
        assertEquals(viaCell, viaInteger);
        assertEquals(1.5, viaInteger.get(a2b()), EPS);
    }

    @Test
    void fractionalMolesAreReadFromTheActualInventory() {
        Map<CompositionData, Double> fractional = Map.of(a(), 2.5, b(), 2.0);
        Map<CompositionData, Double> next = LiquidReaction.advanceMoles(fractional, twoAToB(), 1.0);
        assertEquals(1.25, next.get(a2b()), EPS);
        assertEquals(0.75, next.get(b()), EPS);

        ContentCell cell = new ContentCell(0.7, Map.of(a(), 3.0, b(), 2.0), 450.0);
        ContentCell reacted = LiquidReaction.advance(cell, twoAToB(), 1.5);
        assertEquals(1.5, reacted.moles().get(a2b()), EPS);
        assertEquals(0.5, reacted.moles().get(b()), EPS);
        assertEquals(0.7, reacted.volume(), EPS);
        assertEquals(450.0, reacted.temperature(), EPS);
    }

    @Test
    void resultProjectionKeepsVolumeAndTemperature() {
        ContentCell cell = new ContentCell(0.6, Map.of(a(), 3.0, b(), 2.0), 410.0);
        Map<CompositionData, Double> next = LiquidReaction.advanceMoles(cell.moles(), twoAToB(), 1.0);
        ContentCell projected = LiquidReaction.project(cell, next);
        assertEquals(0.6, projected.volume(), EPS);
        assertEquals(410.0, projected.temperature(), EPS);
        assertEquals(1.5, projected.moles().get(a2b()), EPS);
    }

    @Test
    void simultaneousChannelsShareInputsWhileSeparateStepsKeepTheirOrder() {
        CompositionData p1 = new CompositionData("P1", List.of(new ElementCount(0, 2)));
        CompositionData p2 = new CompositionData("P2", List.of(
                new ElementCount(0, 1), new ElementCount(1, 1)));
        Map<CompositionData, Integer> r1 = Map.of(a(), -2, p1, 1);
        Map<CompositionData, Integer> r2 = Map.of(a(), -1, b(), -1, p2, 1);
        ContentCell start = new ContentCell(1.0, Map.of(a(), 3.0, b(), 2.0), 300.0);

        ContentCell r1ThenR2 =
                LiquidReaction.advance(LiquidReaction.advance(start, r1, 1.0), r2, 1.0);
        ContentCell r2ThenR1 =
                LiquidReaction.advance(LiquidReaction.advance(start, r2, 1.0), r1, 1.0);

        assertTrue(r1ThenR2.moles().values().stream().allMatch(value -> value >= 0.0));
        assertTrue(r2ThenR1.moles().values().stream().allMatch(value -> value >= 0.0));
        assertNotEquals(r1ThenR2.moles(), r2ThenR1.moles());
        var one = new LiquidReaction.Channel(r1, 1.0);
        var two = new LiquidReaction.Channel(r2, 1.0);
        var together = LiquidReaction.advanceBatch(start.moles(), List.of(one, two), Map.of());
        assertEquals(together, LiquidReaction.advanceBatch(start.moles(), List.of(two, one), Map.of()));
        assertEquals(0.9, together.get(p1), EPS);
        assertEquals(1.2, together.get(p2), EPS);
        assertEquals(0.0, together.get(a()), EPS);
        assertEquals(0.8, together.get(b()), EPS);
        assertEquals(start.atomMoles(), LiquidReaction.project(start, together).atomMoles());
        var limited = LiquidReaction.advanceBatch(start.moles(), List.of(one, two), Map.of(p1, 0.25));
        assertEquals(0.25, limited.get(p1), EPS);
        assertEquals(2.0, limited.get(p2), EPS);
        assertEquals(0.5, limited.get(a()), EPS);
        var shared = LiquidReaction.advanceBatch(start.moles(), List.of(one, one), Map.of(p1, 0.5));
        assertEquals(0.5, shared.get(p1), EPS);
        assertEquals(2.0, shared.get(a()), EPS);
    }

    @Test
    void ambiguousFormulaCannotDuplicateAnIntegerInventory() {
        var known = new CompositionData("A", new SpeciesIdentity(a().counts(), Optional.of(0L)));
        assertThrows(IllegalArgumentException.class, () ->
                LiquidReaction.adaptIntegerContents(Map.of("A", 3), List.of(a(), known)));
    }
}
