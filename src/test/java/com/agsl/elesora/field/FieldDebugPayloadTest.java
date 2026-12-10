package com.agsl.elesora.field;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

class FieldDebugPayloadTest {
    @Test
    void payloadRoundTrips() {
        FieldDebugPayload payload = new FieldDebugPayload(List.of(
                new FieldDebugPayload.Cell(new BlockPos(1, 64, -3), 412.5F, 0.75F),
                new FieldDebugPayload.Cell(new BlockPos(-7, 12, 9), 289.25F, 0.0F)), 2,
                new FieldDebugPayload.EnclosureView(true, 27, 305.0F, 1.0F,
                        new BlockPos(0, 60, -2), new BlockPos(2, 62, 0),
                        List.of(new BlockPos(0, 60, -2)), List.of(new BlockPos(1, 61, -1))));

        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        FieldDebugPayload.CODEC.encode(buffer, payload);
        FieldDebugPayload decoded = FieldDebugPayload.CODEC.decode(buffer);

        assertEquals(2, decoded.scale());
        assertEquals(2, decoded.cells().size());
        assertEquals(new BlockPos(1, 64, -3), decoded.cells().get(0).pos());
        assertEquals(412.5F, decoded.cells().get(0).temperature(), 0.0001F);
        assertEquals(0.75F, decoded.cells().get(0).gas(), 0.0001F);
        assertEquals(new BlockPos(-7, 12, 9), decoded.cells().get(1).pos());
        assertEquals(true, decoded.enclosure().sealed());
        assertEquals(27, decoded.enclosure().volume());
        assertEquals(305.0F, decoded.enclosure().temperature(), 0.0001F);
        assertEquals(new BlockPos(2, 62, 0), decoded.enclosure().max());
        assertEquals(1, decoded.enclosure().walls().size());
        assertEquals(1, decoded.enclosure().containers().size());
    }
}
