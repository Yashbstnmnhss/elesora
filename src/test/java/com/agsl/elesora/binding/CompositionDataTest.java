package com.agsl.elesora.binding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import io.netty.buffer.Unpooled;

import net.minecraft.network.FriendlyByteBuf;

import com.agsl.elesora.substance.compound.ElementCount;

class CompositionDataTest {
    private static CompositionData sample() {
        return new CompositionData("Do3Et3Ar2", List.of(
                new ElementCount(4, 3),
                new ElementCount(7, 3),
                new ElementCount(9, 2)));
    }

    @Test
    void streamRoundTrips() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        CompositionData.STREAM_CODEC.encode(buffer, sample());
        CompositionData decoded = CompositionData.STREAM_CODEC.decode(buffer);
        assertEquals(sample(), decoded);
    }

    @Test
    void jsonRoundTrips() {
        JsonElement encoded = CompositionData.CODEC.encodeStart(JsonOps.INSTANCE, sample()).getOrThrow();
        CompositionData decoded = CompositionData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(sample(), decoded);
        assertTrue(encoded.getAsJsonObject().has("formula"));
        assertTrue(encoded.getAsJsonObject().has("counts"));
    }

    @Test
    void emptyIsDetected() {
        assertTrue(CompositionData.EMPTY.empty());
        assertFalse(sample().empty());
    }

    @Test
    void invalidJsonFallsBackToEmpty() {
        JsonElement encoded = JsonParser.parseString("{}");
        CompositionData decoded = CompositionData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertTrue(decoded.empty());
    }
}
