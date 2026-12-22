package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkLiquidStoreTest {
    private static FluidContent content(double amount) {
        return FluidContent.of(new CompositionData("C", List.of(new ElementCount(0, 1))), amount, 305.0);
    }

    @Test
    void storeKeepsOnlyNonEmptyCellsAndRoundTripsNbt() {
        ChunkLiquidStore store = new ChunkLiquidStore(new ChunkPos(1, -2));
        BlockPos first = new BlockPos(16, 64, -32);
        BlockPos second = new BlockPos(17, 64, -31);
        store.put(first, content(2.0));
        store.put(second, content(1.0));
        assertTrue(store.has(first));
        assertEquals(2, store.size());
        store.put(second, FluidContent.EMPTY);
        assertFalse(store.has(second));
        assertEquals(1, store.size());
        CompoundTag tag = store.save();
        ChunkLiquidStore loaded = ChunkLiquidStore.load(tag);
        assertEquals(store.pos(), loaded.pos());
        assertEquals(store.snapshot(), loaded.snapshot());
        assertEquals(2.0, loaded.cell(first).amounts().values().iterator().next(), 1.0e-12);
    }
}
