package com.agsl.elesora.platform.network;

import com.agsl.elesora.binding.firework.FireworkSnapshot;
import com.agsl.elesora.presentation.client.FireworkView;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FireworkPayloadTest {
    @Test
    void snapshotRoundTrips() {
        ResourceLocation id = ResourceLocation.parse("minecraft:firework_rocket");
        FireworkSnapshot snapshot = new FireworkSnapshot(id, "ring",
                new FireworkSnapshot.Params(0.75, 0.4, 0.8, 3), 12345L, 12, 2, 3, 2,
                true, false, List.of(0xFF0000, 0x00FF00, 0x0000FF));
        FireworkPayload payload = new FireworkPayload(Map.of(id, snapshot));

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        FireworkPayload.CODEC.encode(buffer, payload);
        FireworkPayload decoded = FireworkPayload.CODEC.decode(buffer);

        assertEquals(snapshot, decoded.snapshots().get(id));
    }

    @Test
    void emptySnapshotClearsClientViewAfterReload() {
        ResourceLocation id = ResourceLocation.parse("minecraft:firework_rocket");
        FireworkSnapshot snapshot = new FireworkSnapshot(id, "ring",
                new FireworkSnapshot.Params(0.75, 0.4, 0.8, 1), 1L, 12, 2, 1, 1,
                false, false, List.of(0xFF0000));
        FireworkView.accept(new FireworkPayload(Map.of(id, snapshot)));
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        FireworkPayload.CODEC.encode(buffer, new FireworkPayload(Map.of()));
        FireworkView.accept(FireworkPayload.CODEC.decode(buffer));
        assertNull(FireworkView.of(id));
    }
}
