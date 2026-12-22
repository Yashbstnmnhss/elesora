package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.compound.ElementCount;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartialSolidTest {
    private static FluidContent solid(double amount) {
        return FluidContent.of(new CompositionData("Z", List.of(new ElementCount(0, 1))),
                amount, 300.0);
    }

    @Test
    void partialSolidCodecPreservesExactResidual() {
        PartialSolid partial = new PartialSolid(solid(0.37));
        JsonElement json = PartialSolid.CODEC.encodeStart(JsonOps.INSTANCE, partial)
                .result().orElseThrow();
        PartialSolid parsed = PartialSolid.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals(partial, parsed);
        assertEquals(0.37, parsed.totalMoles(), 1.0e-12);
        assertFalse(parsed.empty());
    }

    @Test
    void solidResidualStoreRoundTripsAndRemovesEmptyEntries() {
        SolidResidualStore store = new SolidResidualStore();
        BlockPos pos = new BlockPos(4, 64, 5);
        store.put(pos, new PartialSolid(solid(2.5)));
        assertEquals(1, store.size());
        CompoundTag tag = store.save();
        SolidResidualStore loaded = SolidResidualStore.load(tag);
        assertEquals(2.5, loaded.get(pos).totalMoles(), 1.0e-12);
        loaded.put(pos, PartialSolid.EMPTY);
        assertTrue(loaded.get(pos).empty());
        assertEquals(0, loaded.size());
    }
}
