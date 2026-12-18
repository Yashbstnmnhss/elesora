package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1DropFinishAssemblyTest {
    private static final ResourceLocation BASE = ResourceLocation.parse("minecraft:candle");
    private static final ResourceLocation FINISH = ResourceLocation.parse("minecraft:cyan_dye");
    private static final ResourceLocation OTHER = ResourceLocation.parse("minecraft:honeycomb");

    private static CompositionData baseData() {
        return new CompositionData("B3", new SpeciesIdentity(
                List.of(new ElementCount(0, 1, 2), new ElementCount(1, 0, 1)), Optional.of(11L)));
    }

    private static CompositionData finishData() {
        return new CompositionData("F4", new SpeciesIdentity(
                List.of(new ElementCount(0, 1, 3), new ElementCount(2, 0, 4)), Optional.of(22L)));
    }

    private static FinishAssembly sample() {
        return new FinishAssembly(baseData(), finishData(), List.of(BASE, FINISH));
    }

    @Test
    void legacyNbtWithoutInputsKeepsPartsAndDefaultsToEmptyInputs() {
        CompoundTag old = new CompoundTag();
        old.put("base", CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, baseData()).getOrThrow());
        old.put("finish", CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, finishData()).getOrThrow());
        assertFalse(old.contains("inputs"));
        FinishAssembly parsed = FinishAssembly.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
        assertTrue(parsed.inputs().isEmpty());
        assertEquals(baseData(), parsed.base());
        assertEquals(finishData(), parsed.finish());
        assertEquals(Optional.of(11L), parsed.base().identity().structureHash());
        assertEquals(Optional.of(22L), parsed.finish().identity().structureHash());
        var encoded = (CompoundTag) FinishAssembly.CODEC.encodeStart(NbtOps.INSTANCE, parsed).getOrThrow();
        assertFalse(encoded.contains("inputs"));
        assertEquals(parsed, FinishAssembly.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
    }

    @Test
    void legacyJsonWithoutInputsKeepsPartsAndDefaultsToEmptyInputs() {
        var object = new JsonObject();
        object.add("base", CompositionData.CODEC.encodeStart(JsonOps.INSTANCE, baseData()).getOrThrow());
        object.add("finish", CompositionData.CODEC.encodeStart(JsonOps.INSTANCE, finishData()).getOrThrow());
        FinishAssembly parsed = FinishAssembly.CODEC.parse(JsonOps.INSTANCE, object).getOrThrow();
        assertTrue(parsed.inputs().isEmpty());
        assertEquals(baseData(), parsed.base());
        assertEquals(finishData(), parsed.finish());
    }

    @Test
    void streamCodecRoundTripsWithAndWithoutInputs() {
        for (FinishAssembly value : List.of(sample(), new FinishAssembly(baseData(), finishData(), List.of()))) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            FinishAssembly.STREAM_CODEC.encode(buffer, value);
            FinishAssembly decoded = FinishAssembly.STREAM_CODEC.decode(buffer);
            assertEquals(value, decoded);
            assertEquals(value.inputs(), decoded.inputs());
            assertEquals(value.base(), decoded.base());
            assertEquals(value.finish(), decoded.finish());
            assertEquals(0, buffer.readableBytes());
        }
    }

    @Test
    void legacyStreamBooleanFalseDecodesToEmptyInputs() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        CompositionData.STREAM_CODEC.encode(buffer, baseData());
        CompositionData.STREAM_CODEC.encode(buffer, finishData());
        buffer.writeBoolean(false);
        FinishAssembly decoded = FinishAssembly.STREAM_CODEC.decode(buffer);
        assertTrue(decoded.inputs().isEmpty());
        assertEquals(baseData(), decoded.base());
        assertEquals(finishData(), decoded.finish());
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void structureHashVariantCountsAreMergedAndRoundTrip() {
        FinishAssembly value = sample();
        assertEquals(List.of(new ElementCount(0, 1, 5),
                new ElementCount(1, 0, 1),
                new ElementCount(2, 0, 4)), value.counts());
        assertEquals(Optional.of(11L), value.base().identity().structureHash());
        assertEquals(Optional.of(22L), value.finish().identity().structureHash());
        CompoundTag nbt = (CompoundTag) FinishAssembly.CODEC.encodeStart(NbtOps.INSTANCE, value).getOrThrow();
        FinishAssembly fromNbt = FinishAssembly.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow();
        assertEquals(value, fromNbt);
        assertEquals(Optional.of(11L), fromNbt.base().identity().structureHash());
        assertEquals(Optional.of(22L), fromNbt.finish().identity().structureHash());
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        FinishAssembly.STREAM_CODEC.encode(buffer, value);
        FinishAssembly fromStream = FinishAssembly.STREAM_CODEC.decode(buffer);
        assertEquals(value, fromStream);
        assertEquals(Optional.of(11L), fromStream.base().identity().structureHash());
        assertEquals(Optional.of(22L), fromStream.finish().identity().structureHash());
    }

    @Test
    void mismatchedInputIdsAndInvalidInputListsAreRejected() {
        assertTrue(FinishAssembly.match(List.of(BASE, FINISH),
                Map.of(BASE, baseData(), OTHER, finishData())).isEmpty());
        assertTrue(FinishAssembly.match(List.of(BASE, FINISH),
                Map.of(BASE, baseData(), FINISH, finishData(), OTHER, baseData())).isEmpty());
        assertTrue(FinishAssembly.match(List.of(BASE, FINISH),
                Map.of(BASE, baseData())).isEmpty());
        assertTrue(FinishAssembly.match(List.of(BASE, BASE),
                Map.of(BASE, baseData(), FINISH, finishData())).isEmpty());
        assertTrue(FinishAssembly.match(List.of(BASE),
                Map.of(BASE, baseData())).isEmpty());
        assertTrue(FinishAssembly.match(List.of(BASE, FINISH),
                Map.of(BASE, baseData(), FINISH, CompositionData.EMPTY)).isEmpty());
        var matched = FinishAssembly.match(List.of(FINISH, BASE),
                Map.of(BASE, baseData(), FINISH, finishData())).orElseThrow();
        assertEquals(List.of(FINISH, BASE), matched.inputs());
        assertEquals(finishData(), matched.base());
        assertEquals(baseData(), matched.finish());
        assertThrows(IllegalArgumentException.class,
                () -> new FinishAssembly(baseData(), finishData(), List.of(BASE)));
        assertThrows(IllegalArgumentException.class,
                () -> new FinishAssembly(baseData(), finishData(), List.of(BASE, BASE)));
        assertThrows(IllegalArgumentException.class,
                () -> new FinishAssembly(baseData(), finishData(), List.of(BASE, FINISH, OTHER)));
        assertThrows(IllegalArgumentException.class,
                () -> new FinishAssembly(CompositionData.EMPTY, finishData(), List.of(BASE, FINISH)));
        assertThrows(IllegalArgumentException.class,
                () -> new FinishAssembly(baseData(), CompositionData.EMPTY, List.of(BASE, FINISH)));
    }
}
