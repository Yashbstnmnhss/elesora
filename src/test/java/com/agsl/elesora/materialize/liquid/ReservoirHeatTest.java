package com.agsl.elesora.materialize.liquid;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReservoirHeatTest {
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
}
