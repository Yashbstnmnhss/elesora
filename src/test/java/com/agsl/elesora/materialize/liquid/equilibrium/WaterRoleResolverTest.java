package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaterRoleResolverTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 1, 9.0, 0.5, 2.0, 1.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 1.0, 9.0, 8.0, 9.0, List.of(), false)));
    }

    private static CompositionData species(int first, int second) {
        if (second == 0) {
            return new CompositionData("S" + first, List.of(new ElementCount(first, 1)));
        }
        return new CompositionData("S" + first + second,
                List.of(new ElementCount(first, 1), new ElementCount(second, 1)));
    }

    @Test
    void choosesPrimaryDeterministicallyAndRespectsAdditionalCap() {
        ElementTable table = table();
        CompositionData polar = new CompositionData("P", List.of(new ElementCount(0, 1)));
        CompositionData inert = species(1, 0);
        FluidRules.WaterRole rules = new FluidRules.WaterRole(1.0, 0.35, 0.35, 0.05, 2.0, -100.0, 1);
        List<WaterRoleResolver.Candidate> candidates = List.of(
                new WaterRoleResolver.Candidate("z-inert", inert),
                new WaterRoleResolver.Candidate("a-polar", polar),
                new WaterRoleResolver.Candidate("m-mixed", new CompositionData("M", List.of(
                        new ElementCount(0, 2), new ElementCount(1, 1)))));
        WaterRoleResolver.Resolution first = WaterRoleResolver.resolve(table, candidates, rules);
        WaterRoleResolver.Resolution reversed = WaterRoleResolver.resolve(table,
                List.of(candidates.get(2), candidates.get(1), candidates.get(0)), rules);
        assertEquals("a-polar", first.primary().key());
        assertEquals(first, reversed);
        assertEquals(1, first.additional().size());
        assertTrue(first.additional().getFirst().key().compareTo(first.primary().key()) != 0);
    }

    @Test
    void thresholdsLimitAdditionalWaterLikeSpecies() {
        ElementTable table = table();
        FluidRules.WaterRole strict = new FluidRules.WaterRole(1.0, 0.35, 0.35, 0.05, 2.0, 100.0, 3);
        FluidRules.WaterRole rich = new FluidRules.WaterRole(1.0, 0.35, 0.35, 0.05, 2.0, -100.0, 1);
        List<WaterRoleResolver.Candidate> candidates = List.of(
                new WaterRoleResolver.Candidate("a", species(0, 1)),
                new WaterRoleResolver.Candidate("b", species(1, 0)),
                new WaterRoleResolver.Candidate("c", new CompositionData("C", List.of(
                        new ElementCount(0, 2), new ElementCount(1, 1)))));
        assertTrue(WaterRoleResolver.resolve(table, candidates, strict).additional().isEmpty());
        assertEquals(1, WaterRoleResolver.resolve(table, candidates, rich).additional().size());
    }

    @Test
    void emptyOrAmbiguousCandidatesFailClearly() {
        ElementTable table = table();
        FluidRules.WaterRole rules = FluidRules.WaterRole.DEFAULT;
        assertThrows(IllegalStateException.class,
                () -> WaterRoleResolver.resolve(table, List.of(), rules));
        CompositionData species = species(0, 1);
        assertThrows(IllegalArgumentException.class, () -> WaterRoleResolver.resolve(table, List.of(
                new WaterRoleResolver.Candidate("same", species),
                new WaterRoleResolver.Candidate("same", species(1, 0))), rules));
    }

    @Test
    void snapshotCodecPreservesPrimaryAndAdditionalCandidates() {
        ElementTable table = table();
        FluidRules.WaterRole rules = new FluidRules.WaterRole(1.0, 0.35, 0.35, 0.05, 2.0, -100.0, 1);
        WaterRoleResolver.Resolution resolution = WaterRoleResolver.resolve(table, List.of(
                new WaterRoleResolver.Candidate("polar", new CompositionData("P",
                        List.of(new ElementCount(0, 1)))),
                new WaterRoleResolver.Candidate("mixed", new CompositionData("M",
                        List.of(new ElementCount(0, 2), new ElementCount(1, 1))))), rules);
        WaterRoleSnapshot snapshot = WaterRoleSnapshot.of(resolution);
        JsonElement json = WaterRoleSnapshot.CODEC.encodeStart(JsonOps.INSTANCE, snapshot)
                .result().orElseThrow();
        WaterRoleSnapshot parsed = WaterRoleSnapshot.CODEC.parse(JsonOps.INSTANCE, json)
                .result().orElseThrow();
        assertEquals(snapshot, parsed);
        assertEquals(resolution.primary(), parsed.resolution().primary());
        assertEquals(1, parsed.additional().size());
    }

    @Test
    void scoreUsesElementAxesAndIsStableAcrossCalls() {
        ElementTable table = table();
        CompositionData polar = species(0, 1);
        CompositionData inert = species(1, 0);
        double first = WaterRoleResolver.score(table, polar, FluidRules.WaterRole.DEFAULT);
        double second = WaterRoleResolver.score(table, polar, FluidRules.WaterRole.DEFAULT);
        assertEquals(first, second, 0.0);
        assertTrue(first > WaterRoleResolver.score(table, inert, FluidRules.WaterRole.DEFAULT));
    }
}
