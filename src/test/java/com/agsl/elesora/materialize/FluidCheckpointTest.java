package com.agsl.elesora.materialize;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.ReservoirHeat;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class FluidCheckpointTest {
    private static FluidCheckpoint empty() {
        return new FluidCheckpoint(new ContentField(), new ReservoirHeat(), new GasSavedData(),
                new HeatLedger(), new ContentLedger());
    }

    @Test
    void liveGasAndFieldRestoreFromTheSameCut() {
        var checkpoint = empty();
        var grid = new GasGrid();
        checkpoint.gas().bind(grid);
        var cell = ContentCell.of(new CompositionData("test", List.of(new ElementCount(1, 2, 3))), 2, 0.5, 320);
        checkpoint.field().put(BlockPos.ZERO, cell);
        assertTrue(checkpoint.isDirty());
        var before = checkpoint.save(new CompoundTag(), null);
        checkpoint.setDirty(false);
        var gas = GasSubstance.synthetic(5, 0.1);
        assertTrue(grid.tryDeposit(0, 1, 0, Map.of(gas, 2.0), 320, () -> {
            checkpoint.field().put(BlockPos.ZERO, ContentCell.EMPTY);
            return true;
        }));
        grid.refreshAvailability((x, y, z) -> true);
        var after = checkpoint.save(new CompoundTag(), null);
        var original = FluidCheckpoint.load(before, null);
        var recovered = FluidCheckpoint.load(after, null);
        assertEquals(cell, original.field().cell(BlockPos.ZERO));
        assertEquals(0, original.gas().size());
        assertTrue(recovered.field().cell(BlockPos.ZERO).empty());
        var restored = new GasGrid();
        recovered.gas().bind(restored);
        assertEquals(2, restored.totalMoles());
        grid.clear();
        checkpoint.setDirty(false);
        assertTrue(checkpoint.isDirty());
        assertEquals(0, FluidCheckpoint.load(checkpoint.save(new CompoundTag(), null), null).gas().size());
        after.remove("reservoirs");
        assertThrows(IllegalStateException.class, () -> FluidCheckpoint.load(after, null));
    }

    @Test
    void dirtyPropagationAndReentrancy() {
        var checkpoint = empty();
        for (FluidPart part : List.of(checkpoint.field(), checkpoint.gas(), checkpoint.reservoirs(),
                checkpoint.heat(), checkpoint.environment())) {
            checkpoint.setDirty(false);
            assertTrue(checkpoint.begin());
            assertFalse(checkpoint.begin());
            part.setDirty();
            assertFalse(part.isDirty());
            assertFalse(checkpoint.isDirty());
            checkpoint.finish();
            assertTrue(checkpoint.isDirty());
        }
    }

    private static CompoundTag stack(int count) {
        var tag = new CompoundTag();
        tag.putInt("count", count);
        return tag;
    }

    private static CompoundTag next(CompoundTag history, int count) {
        var rows = new ListTag();
        var change = new CompoundTag();
        change.putInt("slot", 1);
        change.put("before", stack(count));
        change.put("after", stack(count + 1));
        rows.add(change);
        return PlayerFluidExchange.append(history, rows);
    }

    @Test
    void receiptsWorkInBothDirectionsAndRejectConflicts() {
        var zero = new CompoundTag();
        var one = next(zero, 0);
        var two = next(one, 1);
        var three = next(two, 2);
        var plan = new TreeMap<Integer, CompoundTag>();
        assertTrue(PlayerFluidExchange.plan(three, one, plan, slot -> stack(1)));
        assertEquals(stack(3), plan.get(1));
        plan.clear();
        assertTrue(PlayerFluidExchange.plan(one, three, plan, slot -> stack(3)));
        assertEquals(stack(1), plan.get(1));
        assertFalse(PlayerFluidExchange.plan(two, next(zero, 42), new TreeMap<>(), slot -> stack(1)));
        assertFalse(PlayerFluidExchange.plan(three, one, new TreeMap<>(), slot -> stack(99)));
        var expired = three;
        for (int i = 3; i < 36; i++) {
            expired = next(expired, i);
        }
        assertFalse(PlayerFluidExchange.plan(expired, one, new TreeMap<>(), slot -> stack(1)));
        var checkpoint = empty();
        checkpoint.record("player", three);
        var stored = checkpoint.save(new CompoundTag(), null);
        assertEquals(three, FluidCheckpoint.load(stored, null).history("player"));
    }
}
