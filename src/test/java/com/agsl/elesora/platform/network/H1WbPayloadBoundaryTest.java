package com.agsl.elesora.platform.network;

import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class H1WbPayloadBoundaryTest {
    private static final String SYMBOL_4 = "Abcd";
    private static final String KEY_64 = "k".repeat(64);
    private static final String TAG_32 = "t".repeat(32);

    @Test
    void emptyTableRoundTripsWithExactWireSize() {
        ElementTable table = new ElementTable(Long.MIN_VALUE, List.of());
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        ElementTablePayload.CODEC.encode(buffer, new ElementTablePayload(table));
        assertEquals(9, buffer.writerIndex());

        ElementTable decoded = ElementTablePayload.CODEC.decode(buffer).table();
        assertEquals(0, buffer.readableBytes());
        assertEquals(table, decoded);
    }

    @Test
    void exactFieldCapacityBoundariesRoundTrip() {
        Element element = new Element(0, 1, 2, SYMBOL_4, KEY_64, 3, 1.25, -2.5, 3.75, 0.125,
                List.of(TAG_32, TAG_32), true, 4, 0.5, false);
        ElementTable table = new ElementTable(Long.MAX_VALUE, List.of(element));
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        ElementTablePayload.CODEC.encode(buffer, new ElementTablePayload(table));
        ElementTable decoded = ElementTablePayload.CODEC.decode(buffer).table();

        assertEquals(0, buffer.readableBytes());
        assertEquals(table, decoded);
        assertEquals(SYMBOL_4, decoded.at(0).symbol());
        assertEquals(KEY_64, decoded.at(0).key());
        assertEquals(List.of(TAG_32, TAG_32), decoded.at(0).tags());
    }

    @Test
    void wireSchemaMatchesDeclaredFieldsWithoutTrailingBytes() {
        Element element = new Element(5, 1, 2, "Ab", "k", 3, 1.25, -2.5, 3.75, 0.125,
                List.of(), false, 7, 0.5, true);
        ElementTable table = new ElementTable(42L, List.of(element));
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        ElementTablePayload.CODEC.encode(buffer, new ElementTablePayload(table));
        assertEquals(62, buffer.writerIndex());

        ElementTable decoded = ElementTablePayload.CODEC.decode(buffer).table();
        assertEquals(0, buffer.readableBytes());
        assertEquals(table, decoded);
    }

    @Test
    void invalidWireStringsAtExactCapacityAreAccepted() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        writeElementPrefix(buffer);
        writeWireString(buffer, SYMBOL_4);
        writeWireString(buffer, KEY_64);
        writeTail(buffer, List.of(TAG_32));

        ElementTable decoded = ElementTablePayload.CODEC.decode(buffer).table();
        assertEquals(0, buffer.readableBytes());
        assertEquals(SYMBOL_4, decoded.at(0).symbol());
        assertEquals(KEY_64, decoded.at(0).key());
        assertEquals(List.of(TAG_32), decoded.at(0).tags());
    }

    @Test
    void oversizedSymbolIsRejectedOnEncodeAndDecode() {
        Element tooLong = new Element(0, 1, 2, "Abcde", "k", 3, 1.0, 2.0, 3.0, 4.0,
                List.of(), false, 1, 0.5, true);
        assertThrows(EncoderException.class, () -> ElementTablePayload.CODEC.encode(
                new FriendlyByteBuf(Unpooled.buffer()),
                new ElementTablePayload(new ElementTable(1L, List.of(tooLong)))));

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        writeElementPrefix(buffer);
        writeWireString(buffer, "Abcde");
        assertThrows(DecoderException.class, () -> ElementTablePayload.CODEC.decode(buffer));
    }

    @Test
    void oversizedKeyIsRejectedOnEncodeAndDecode() {
        Element tooLong = new Element(0, 1, 2, "Ab", "k".repeat(65), 3, 1.0, 2.0, 3.0, 4.0,
                List.of(), false, 1, 0.5, true);
        assertThrows(EncoderException.class, () -> ElementTablePayload.CODEC.encode(
                new FriendlyByteBuf(Unpooled.buffer()),
                new ElementTablePayload(new ElementTable(1L, List.of(tooLong)))));

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        writeElementPrefix(buffer);
        writeWireString(buffer, "Ab");
        writeWireString(buffer, "k".repeat(65));
        assertThrows(DecoderException.class, () -> ElementTablePayload.CODEC.decode(buffer));
    }

    @Test
    void oversizedTagIsRejectedOnEncodeAndDecode() {
        Element tooLong = new Element(0, 1, 2, "Ab", "k", 3, 1.0, 2.0, 3.0, 4.0,
                List.of("t".repeat(33)), false, 1, 0.5, true);
        assertThrows(EncoderException.class, () -> ElementTablePayload.CODEC.encode(
                new FriendlyByteBuf(Unpooled.buffer()),
                new ElementTablePayload(new ElementTable(1L, List.of(tooLong)))));

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        writeElementPrefix(buffer);
        writeWireString(buffer, "Ab");
        writeWireString(buffer, "k");
        buffer.writeVarInt(0);
        buffer.writeDouble(0.0);
        buffer.writeDouble(0.0);
        buffer.writeDouble(0.0);
        buffer.writeDouble(0.0);
        buffer.writeVarInt(1);
        writeWireString(buffer, "t".repeat(33));
        assertThrows(DecoderException.class, () -> ElementTablePayload.CODEC.decode(buffer));
    }

    @Test
    void declaredWireStringOverByteLimitIsRejected() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeLong(1L);
        buffer.writeVarInt(1);
        buffer.writeVarInt(0);
        buffer.writeVarInt(1);
        buffer.writeVarInt(2);
        buffer.writeVarInt(13);
        buffer.writeBytes(new byte[13]);
        assertThrows(DecoderException.class, () -> ElementTablePayload.CODEC.decode(buffer));
    }

    @Test
    void truncatedPayloadIsRejected() {
        Element element = new Element(0, 1, 2, "Ab", "k", 3, 1.25, -2.5, 3.75, 0.125,
                List.of(TAG_32), true, 4, 0.5, false);
        ElementTable table = new ElementTable(7L, List.of(element));
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        ElementTablePayload.CODEC.encode(buffer, new ElementTablePayload(table));
        int encodedLength = buffer.writerIndex();
        byte[] bytes = new byte[encodedLength];
        buffer.readBytes(bytes);

        assertThrows(RuntimeException.class, () -> ElementTablePayload.CODEC.decode(
                new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes, 0, encodedLength - 1))));
        assertThrows(RuntimeException.class, () -> ElementTablePayload.CODEC.decode(
                new FriendlyByteBuf(Unpooled.buffer(0))));
    }

    private static void writeElementPrefix(FriendlyByteBuf buffer) {
        buffer.writeLong(11L);
        buffer.writeVarInt(1);
        buffer.writeVarInt(0);
        buffer.writeVarInt(1);
        buffer.writeVarInt(2);
    }

    private static void writeTail(FriendlyByteBuf buffer, List<String> tags) {
        buffer.writeVarInt(0);
        buffer.writeDouble(0.0);
        buffer.writeDouble(0.0);
        buffer.writeDouble(0.0);
        buffer.writeDouble(0.0);
        buffer.writeVarInt(tags.size());
        for (String tag : tags) {
            writeWireString(buffer, tag);
        }
        buffer.writeBoolean(false);
        buffer.writeVarInt(0);
        buffer.writeDouble(1.0);
        buffer.writeBoolean(true);
    }

    private static void writeWireString(FriendlyByteBuf buffer, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        buffer.writeVarInt(bytes.length);
        buffer.writeBytes(bytes);
    }
}
