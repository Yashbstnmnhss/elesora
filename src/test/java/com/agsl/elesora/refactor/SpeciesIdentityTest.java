package com.agsl.elesora.refactor;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SpeciesIdentityTest {
    private static final ElementCount LIGHT = new ElementCount(2, 0, 1);
    private static final ElementCount HEAVY = new ElementCount(2, 1, 1);

    @Test
    void aliasesAndOrderAreViewsButStoichiometryAndStructureAreIdentity() {
        var a = new CompositionData("XY", List.of(LIGHT, HEAVY));
        var b = new CompositionData("alias", List.of(HEAVY, LIGHT));
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertEquals(a.canonicalKey(), b.canonicalKey());
        assertNotEquals(a, new CompositionData("XY", List.of(HEAVY, LIGHT, HEAVY, LIGHT)));
        var known = new CompositionData("XY", new SpeciesIdentity(a.counts(), Optional.of(0L)));
        assertNotEquals(a, known);
        var cell = ContentCell.fromEntries(1, List.of(new ContentCell.Entry(a, 1.25),
                new ContentCell.Entry(b, 0.75), new ContentCell.Entry(known, 1.0)), 300);
        assertEquals(2, cell.moles().size());
        assertEquals(2.0, cell.moles().get(b));
        assertEquals(1.0, cell.moles().get(known));
    }

    @Test
    void legacyWireLeavesFollowingFieldIntact() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeUtf("X", 64);
            buffer.writeVarInt(1);
            ElementCount.STREAM_CODEC.encode(buffer, HEAVY);
            buffer.writeDouble(2.5);
            var decoded = CompositionData.STREAM_CODEC.decode(buffer);
            assertTrue(decoded.identity().structureHash().isEmpty());
            assertEquals(List.of(HEAVY), decoded.counts());
            assertEquals(2.5, buffer.readDouble());
        } finally {
            buffer.release();
        }
    }

    @Test
    void gasRoundTripKeepsStructureAndVariantEvenForIdenticalLabels() {
        var a = new GasSubstance(new SpeciesIdentity(List.of(HEAVY), Optional.of(0L)), "X", 1, 1);
        var b = new GasSubstance(new SpeciesIdentity(List.of(HEAVY), Optional.of(7L)), "X", 1, 1);
        assertEquals(a, new GasSubstance(a.identity(), "alias", 2, 3));
        assertNotEquals(a, b);
        var encoded = GasSubstance.CODEC.encodeStart(JsonOps.INSTANCE, a).getOrThrow();
        assertEquals(a, GasSubstance.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
        GasGrid grid = new GasGrid();
        grid.inject(a, 0, 0, 0, 1.0, 300);
        grid.inject(b, 0, 0, 0, 2.0, 300);
        GasSavedData saved = new GasSavedData();
        saved.capture(grid);
        GasGrid restored = new GasGrid();
        GasSavedData.load(saved.save(new CompoundTag(), null), null).applyTo(restored);
        var parts = restored.nodes().getFirst().parts();
        assertEquals(2, parts.size());
        assertEquals(1.0, parts.get(a).moles(), 1e-9);
        assertEquals(2.0, parts.get(b).moles(), 1e-9);
    }
}
