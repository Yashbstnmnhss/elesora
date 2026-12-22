package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReservoirHeatTest {
    @Test
    void rechargeExchangesOnlyBoundMediumEvenWhenItIsNotDominant() {
        var medium = new CompositionData("A", List.of(new ElementCount(0, 1)));
        var solute = new CompositionData("B", List.of(new ElementCount(1, 1)));
        var start = new ReservoirHeat.State(6500.0, 5.0, 10.0, 1300.0, 10.0, 0.5,
                Map.of(medium, 0.2, solute, 0.8));
        var refilled = start.recharged(medium);
        assertEquals(7.5, refilled.volume(), 1.0e-9);
        assertEquals(4.0, refilled.volume() * refilled.species().get(solute), 1.0e-9);
        var excess = refilled.inject(solute, 6.0, 1300).recharged(medium);
        assertEquals(10.0, excess.volume() * excess.species().get(solute), 1.0e-9);
        assertEquals(1300.0, excess.temperature(), 1.0e-9);
    }

    private static ReservoirRules.Entry entry() {
        return new ReservoirRules.Entry("#minecraft:lava",
                ResourceLocation.parse("minecraft:lava_bucket"), 1300.0, 3000.0,
                100000.0, 0.1, 0.25);
    }

    @Test
    void backfillParsesAnchorAndBodyKeys() {
        long anchor = new net.minecraft.core.BlockPos(1234, 56, -78).asLong();
        assertEquals(anchor, ReservoirHeat.backfill("#minecraft:water|" + anchor));
        assertEquals(new net.minecraft.core.BlockPos(48, -80, 112).asLong(),
                ReservoirHeat.backfill("#minecraft:water|body:3,-5,7"));
        assertNull(ReservoirHeat.backfill("#minecraft:water|body:3,-5"));
        assertNull(ReservoirHeat.backfill("no-separator"));
    }

    @Test
    void oldSaveWithoutRepresentativeIsBackfilledOnLoad() {
        net.minecraft.nbt.CompoundTag state = new net.minecraft.nbt.CompoundTag();
        state.putString("fluid", "#minecraft:water|body:3,-5,7");
        state.putDouble("heat", 300000.0);
        state.putDouble("volume", 1000.0);
        state.putDouble("base_volume", 1000.0);
        state.putDouble("base_temperature", 300.0);
        state.putDouble("heat_capacity", 1000.0);
        state.putDouble("recharge", 0.0);
        state.put("species", new net.minecraft.nbt.ListTag());
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        list.add(state);
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.put("states", list);
        ReservoirHeat loaded = ReservoirHeat.load(tag, null);
        assertEquals(1, loaded.stateCount());
        assertEquals(1, loaded.representativeCount());
        assertEquals(new net.minecraft.core.BlockPos(48, -80, 112).asLong(),
                loaded.representativeFor("#minecraft:water|body:3,-5,7"));
    }

    @Test
    void startsAtBaseTemperatureAndExtractionKeepsTemperature() {
        ReservoirHeat.State state = ReservoirHeat.State.of(entry());
        assertEquals(1300.0, state.temperature(), 1.0e-9);
        ReservoirHeat.Extraction extraction = state.extract(1000.0);
        assertTrue(extraction.volume() > 0.0);
        assertEquals(1300.0, extraction.state().temperature(), 1.0e-9);
        assertTrue(extraction.heat() > 0.0);
        assertTrue(extraction.state().heat() < state.heat());
    }

    @Test
    void exchangeHeatMovesTemperatureAndRechargeReturnsToBase() {
        ReservoirHeat.State state = ReservoirHeat.State.of(entry());
        ReservoirHeat.State cooled = state.exchangeHeat(
                -state.effectiveCapacity() * 100.0);
        assertTrue(cooled.temperature() < state.temperature());
        ReservoirHeat.State recharged = cooled.extract(0.0).state().recharged();
        assertTrue(recharged.temperature() > cooled.temperature());
        for (int step = 0; step < 1000; step++) {
            recharged = recharged.recharged();
        }
        assertEquals(1300.0, recharged.temperature(), 1.0);
    }

    @Test
    void rulesExposeFiniteHeatBudget() {
        ReservoirRules.Entry value = entry();
        assertTrue(value.heatCapacity() > 0.0);
        assertTrue(value.baseVolume() > 0.0);
        assertTrue(value.recharge() > 0.0);
        assertEquals(2, ReservoirRules.DEFAULT.reservoirs().size());
    }

    @Test
    void traceOnlyReservoirKeepsItsFormulaAndAtoms() {
        CompositionData trace = new CompositionData("X", List.of(new ElementCount(0, 1)));
        ReservoirHeat.State state = new ReservoirHeat.State(0.0, 1.0, 1.0, 300.0, 1.0, 0.0,
                Map.of(trace, 1.0e-10));
        CompositionData projected = state.composition();
        assertFalse(projected.empty());
        assertEquals("X", projected.formula());
        assertEquals(1, projected.counts().size());
        assertEquals(1, projected.counts().getFirst().count());
    }

    @Test
    void compositionKeepsEveryNonZeroElement() {
        CompositionData first = new CompositionData("A", List.of(new ElementCount(0, 1)));
        CompositionData second = new CompositionData("B", List.of(new ElementCount(1, 1)));
        Map<CompositionData, Double> species = new LinkedHashMap<>();
        species.put(first, 0.4);
        species.put(second, 0.6);
        ReservoirHeat.State state = new ReservoirHeat.State(0.0, 1.0, 1.0, 300.0, 1.0, 0.0,
                species);
        Set<Integer> elements = state.composition().counts().stream()
                .map(ElementCount::elementIndex).collect(Collectors.toSet());
        assertEquals(Set.of(0, 1), elements);
    }

    @Test
    void stateNormalizesFractionsAndRejectsNoOpInjectionsAndExtractions() {
        CompositionData first = new CompositionData("A", List.of(new ElementCount(0, 1)));
        CompositionData second = new CompositionData("B", List.of(new ElementCount(1, 1)));
        CompositionData zero = new CompositionData("Z", List.of(new ElementCount(2, 1)));
        Map<CompositionData, Double> species = new LinkedHashMap<>();
        species.put(first, 2.0);
        species.put(second, 6.0);
        species.put(zero, 0.0);
        var state = new ReservoirHeat.State(800.0, 4.0, 10.0, 300.0, 10.0, 0.5, species);
        assertEquals(2, state.species().size());
        assertEquals(0.25, state.species().get(first), 1.0e-12);
        assertEquals(0.75, state.species().get(second), 1.0e-12);
        assertEquals(1.0, state.species().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1.0e-12);
        assertEquals(second, state.dominant());

        assertSame(state, state.inject(null, 1.0, 400.0));
        assertSame(state, state.inject(CompositionData.EMPTY, 1.0, 400.0));
        assertSame(state, state.inject(first, 0.0, 400.0));
        assertSame(state, state.inject(first, -1.0, 400.0));

        for (double requested : List.of(0.0, -1.0)) {
            var none = state.extract(requested);
            assertSame(state, none.state());
            assertEquals(0.0, none.volume(), 0.0);
            assertEquals(0.0, none.heat(), 0.0);
            assertEquals(CompositionData.EMPTY, none.composition());
        }
        var extraction = state.extract(0.5);
        assertEquals(0.5, extraction.volume(), 1.0e-12);
        assertEquals(100.0, extraction.heat(), 1.0e-12);
        assertEquals(3.5, extraction.state().volume(), 1.0e-12);
        assertEquals(700.0, extraction.state().heat(), 1.0e-12);

        var zeroVolume = new ReservoirHeat.State(0.0, 0.0, 10.0, 300.0, 10.0, 0.5, species);
        assertSame(zeroVolume, zeroVolume.extract(1.0).state());
        var emptySpecies = new ReservoirHeat.State(0.0, 4.0, 10.0, 300.0, 10.0, 0.5, Map.of());
        assertSame(emptySpecies, emptySpecies.extract(1.0).state());
    }

    @Test
    void backfillRejectsNullEmptyTailAndNonNumericCoordinates() {
        assertNull(ReservoirHeat.backfill(null));
        assertNull(ReservoirHeat.backfill("elesora:water|"));
        assertNull(ReservoirHeat.backfill("elesora:water|body:a,b,c"));
        assertNull(ReservoirHeat.backfill("elesora:water|not-a-long"));
    }
}
