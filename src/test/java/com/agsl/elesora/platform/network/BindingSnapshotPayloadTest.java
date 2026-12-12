package com.agsl.elesora.platform.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

class BindingSnapshotPayloadTest {
    @Test
    void snapshotRoundTrips() {
        BindingSnapshotPayload payload = new BindingSnapshotPayload(List.of(
                new BindingSnapshotPayload.Entry(ResourceLocation.parse("minecraft:iron_ingot"),
                        "Fe2", 0xA12722, "piglin", "music_disc_13", 1, 12.5F, 0.111F,
                        1811.0F, 3134.0F, true, true,
                        List.of("head Fe2", "handle C6"))));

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
        assertEquals(1, entry.phase());
        assertEquals(12.5F, entry.mass(), 0.0001F);
        assertEquals(0.111F, entry.volume(), 0.0001F);
        assertEquals(1811.0F, entry.melting(), 0.001F);
        assertEquals(3134.0F, entry.boiling(), 0.001F);
        assertEquals(List.of("head Fe2", "handle C6"), entry.parts());
        assertTrue(entry.artifact());
        assertTrue(entry.massUnstable());
    }
}
