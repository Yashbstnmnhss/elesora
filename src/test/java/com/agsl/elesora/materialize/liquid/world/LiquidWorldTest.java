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
import static org.junit.jupiter.api.Assertions.assertThrows;

class LiquidWorldTest {
    private static FluidContent content(int element, double amount) {
        return FluidContent.of(new CompositionData("C" + element, List.of(new ElementCount(element, 1))),
                amount, 300.0);
    }

    @Test
    void worldStoresCellsAcrossChunksAndRoundTripsSave() {
        LiquidWorld world = new LiquidWorld();
        BlockPos near = new BlockPos(1, 64, 1);
        BlockPos far = new BlockPos(40, 64, -40);
        world.put(near, content(0, 1.0));
        world.put(far, content(1, 2.0));
        assertEquals(2, world.size());
        assertEquals(2, world.loadedChunks().size());
        assertEquals(content(1, 2.0), world.cell(far));
        CompoundTag tag = world.save();
        LiquidWorld loaded = LiquidWorld.load(tag);
        assertEquals(world.snapshot(), loaded.snapshot());
        assertEquals(world.lastAppliedTransaction(), loaded.lastAppliedTransaction());
    }

    @Test
    void journalTransactionIsAtomicIdempotentAndRejectsConflicts() {
        LiquidWorld world = new LiquidWorld();
        BlockPos first = new BlockPos(1, 64, 1);
        BlockPos second = new BlockPos(40, 64, 1);
        world.put(first, content(0, 1.0));
        LiquidJournal.Transaction transaction = LiquidJournal.capture(7L,
                Map.of(first, content(0, 1.0), second, FluidContent.EMPTY),
                Map.of(first, content(0, 0.25), second, content(0, 0.75)));
        assertEquals(7L, transaction.id());
        world.apply(transaction);
        assertEquals(content(0, 0.25), world.cell(first));
        assertEquals(content(0, 0.75), world.cell(second));
        assertEquals(7L, world.lastAppliedTransaction());
        world.apply(transaction);
        assertEquals(7L, world.lastAppliedTransaction());
        assertEquals(content(0, 0.75), world.cell(second));
        CompoundTag journalTag = LiquidJournal.write(transaction);
        assertEquals(transaction, LiquidJournal.read(journalTag));
        LiquidJournal.Transaction wrong = LiquidJournal.capture(8L,
                Map.of(first, content(0, 9.0)), Map.of(first, content(0, 1.0)));
        assertThrows(IllegalStateException.class, () -> world.apply(wrong));
    }

    @Test
    void commitChangesBuildsJournalAndKeepsUnmodifiedCells() {
        LiquidWorld world = new LiquidWorld();
        BlockPos position = new BlockPos(2, 64, 2);
        world.put(position, content(0, 1.0));
        Map<BlockPos, FluidContent> snapshot = world.commitChanges(
                Map.of(position, content(0, 0.5)));
        assertEquals(content(0, 0.5), snapshot.get(position));
        assertEquals(1L, world.lastAppliedTransaction());
    }
}
