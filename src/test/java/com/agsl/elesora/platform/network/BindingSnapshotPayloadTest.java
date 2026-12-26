package com.agsl.elesora.platform.network;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.query.BindingPart;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BindingSnapshotPayloadTest {
    @Test
    void snapshotRoundTrips() {
        var expected = new BindingIdentity(
                new SpeciesIdentity(List.of(new ElementCount(3, 0, 2),
                        new ElementCount(7, 1, 1)), Optional.of(17L)),
                new TraitSet(Map.of(
                        ResourceLocation.parse("elesora:color"),
                        new TraitValue.Vector(List.of(0.1, 0.5, 0.9)),
                        ResourceLocation.parse("elesora:state"),
                        new TraitValue.Scalar(0.25),
                        ResourceLocation.parse("elesora:species"),
                        new TraitValue.Symbol(ResourceLocation.parse("elesora:test")))));
        BindingSnapshotPayload payload = new BindingSnapshotPayload(List.of(
                new BindingSnapshotPayload.Entry(ResourceLocation.parse("minecraft:iron_ingot"),
                        "Fe2", 0xA12722, "piglin", "music_disc_13", "elesora:ingot", 1, 12.5F, 0.111F,
                        1811.0F, 3134.0F, true, true,
                        List.of("head Fe2", "handle C6"),
                        expected, List.of(new BindingPart("head", "minecraft:iron_ingot", 3, Optional.of(expected), true),
                                new BindingPart("content", "unknown", 1, Optional.empty(), false)),"PARTIAL_CONTAINER_REFERENCE")));

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        BindingSnapshotPayload.CODEC.encode(buffer, payload);
        BindingSnapshotPayload decoded = BindingSnapshotPayload.CODEC.decode(buffer);

        assertEquals(1, decoded.entries().size());
        BindingSnapshotPayload.Entry entry = decoded.entries().getFirst();
        assertEquals(ResourceLocation.parse("minecraft:iron_ingot"), entry.id());
        assertEquals("Fe2", entry.formula());
        assertEquals(0xA12722, entry.color());
        assertEquals("piglin", entry.pattern());
        assertEquals("music_disc_13", entry.sound());
        assertEquals("elesora:ingot", entry.form());
        assertEquals(1, entry.phase());
        assertEquals(12.5F, entry.mass(), 0.0001F);
        assertEquals(0.111F, entry.volume(), 0.0001F);
        assertEquals(1811.0F, entry.melting(), 0.001F);
        assertEquals(3134.0F, entry.boiling(), 0.001F);
        assertEquals(List.of("head Fe2", "handle C6"), entry.parts());
        assertEquals(List.of(new ElementCount(3, 0, 2), new ElementCount(7, 1, 1)), entry.counts());
        assertEquals(expected, entry.identity());
        assertEquals("PARTIAL_CONTAINER_REFERENCE",entry.materialEvidence());
        assertEquals(payload.entries().getFirst().partIdentities(), entry.partIdentities());
        assertEquals(0, buffer.readableBytes());
        buffer.release();
        assertTrue(entry.artifact());
        assertTrue(entry.massUnstable());
    }
}
