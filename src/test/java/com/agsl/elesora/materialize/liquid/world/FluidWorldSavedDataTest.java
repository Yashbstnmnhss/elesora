package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidWorldSavedDataTest {
    private static FluidContent content(double amount) {
        return FluidContent.of(new CompositionData("V", List.of(new ElementCount(0, 1))), amount, 300.0);
    }

    @Test
    void savedDataRoundTripsWorldAndMetadata() {
        LiquidWorld world = new LiquidWorld();
        BlockPos pos = new BlockPos(3, 64, 4);
        world.put(pos, content(1.0));
        FluidWorldSavedData data = new FluidWorldSavedData(world, FluidWorldMetadata.initial(99L), null);
        CompoundTag tag = data.save(new CompoundTag(), null);
        FluidWorldSavedData loaded = FluidWorldSavedData.load(tag, null);
        assertEquals(content(1.0), loaded.world().cell(pos));
        assertEquals(99L, loaded.metadata().ruleHash());
        assertTrue(loaded.metadata().current());
        assertNull(loaded.pending());
    }

    @Test
    void pendingJournalRecoversOnLoadWithoutDoubleApplying() {
        LiquidWorld world = new LiquidWorld();
        BlockPos pos = new BlockPos(3, 64, 4);
        world.put(pos, content(1.0));
        LiquidJournal.Transaction transaction = LiquidJournal.capture(4L,
                Map.of(pos, content(1.0)), Map.of(pos, content(0.25)));
        FluidWorldSavedData data = new FluidWorldSavedData(world, FluidWorldMetadata.initial(7L), transaction);
        assertEquals(content(0.25), data.world().cell(pos));
        assertEquals(4L, data.world().lastAppliedTransaction());
        assertNull(data.pending());
        CompoundTag tag = data.save(new CompoundTag(), null);
        FluidWorldSavedData loaded = FluidWorldSavedData.load(tag, null);
        assertEquals(content(0.25), loaded.world().cell(pos));
        assertEquals(4L, loaded.world().lastAppliedTransaction());
    }
}
