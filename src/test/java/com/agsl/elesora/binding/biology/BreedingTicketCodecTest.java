package com.agsl.elesora.binding.biology;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BreedingTicketCodecTest {
    private static BreedingPreflight.Ticket ticket() {
        var first = new TreeMap<>(Map.of("x", new HeredityPlan.Alleles("a", "b"),
                "z", new HeredityPlan.Alleles("e", "f")));
        var second = new TreeMap<>(Map.of("x", new HeredityPlan.Alleles("c", "d"),
                "z", new HeredityPlan.Alleles("g", "h")));
        var firstId = new UUID(0, 2);
        var secondId = new UUID(0, 3);
        var context = new BreedingEventPlan.Context(1, -9, 3, new UUID(0, 1), firstId, secondId, 2);
        var candidate = BreedingEventPlan.plan(context, first, second, 2, 32).orElseThrow();
        var parentA = new BreedingPreflight.Parent(firstId, 1, 2, first);
        var parentB = new BreedingPreflight.Parent(secondId, 3, 4, second);
        return BreedingPreflight.prepare(candidate, parentA, parentB, 2, 32).orElseThrow();
    }

    @Test
    void roundTripPreservesFullTicketAndReplay() {
        var original = ticket();
        byte[] encoded = BreedingTicketCodec.encode(original, 2, 32, 1024).orElseThrow();
        var restored = BreedingTicketCodec.decode(encoded, 2, 32, 1024).orElseThrow();
        assertEquals(original, restored);
        assertArrayEquals(encoded, BreedingTicketCodec.encode(restored, 2, 32, 1024).orElseThrow());
        assertEquals(BreedingPreflight.Decision.REPLAY,
                BreedingPreflight.evaluate(original, null, null, restored, 2, 32));
    }

    @Test
    void formatOneMatchesIndependentBigEndianFixture() {
        byte[] expected = HexFormat.of().parseHex(
                "454c42540000000100000001fffffffffffffff70000000000000003"
                + "0000000000000000000000000000000100000000000000000000000000000002"
                + "00000000000000000000000000000003000000020000000000000001"
                + "00000000000000020000000000000003000000000000000400000002"
                + "00000001780000000161000000016200000001630000000164"
                + "000000017a0000000165000000016600000001670000000168");
        assertArrayEquals(expected, BreedingTicketCodec.encode(ticket(), 2, 32, 1024).orElseThrow());
        assertEquals(ticket(), BreedingTicketCodec.decode(expected, 2, 32, 1024).orElseThrow());
    }

    @Test
    void rejectsEveryTruncationAndTrailingBytes() {
        byte[] encoded = BreedingTicketCodec.encode(ticket(), 2, 32, 1024).orElseThrow();
        byte[] snapshot = encoded.clone();
        for (int length = 0; length < encoded.length; length++) {
            assertTrue(BreedingTicketCodec.decode(Arrays.copyOf(encoded, length), 2, 32, 1024).isEmpty(),
                    "accepted length " + length);
        }
        assertTrue(BreedingTicketCodec.decode(Arrays.copyOf(encoded, encoded.length + 1), 2, 32, 1024).isEmpty());
        assertArrayEquals(snapshot, encoded);
    }

    @Test
    void rejectsUnknownVersionsInvalidLociAndMalformedUtf8() {
        byte[] encoded = BreedingTicketCodec.encode(ticket(), 2, 32, 1024).orElseThrow();
        byte[] format = encoded.clone();
        ByteBuffer.wrap(format).putInt(4, 2);
        assertTrue(BreedingTicketCodec.decode(format, 2, 32, 1024).isEmpty());
        byte[] algorithm = encoded.clone();
        ByteBuffer.wrap(algorithm).putInt(8, 2);
        assertTrue(BreedingTicketCodec.decode(algorithm, 2, 32, 1024).isEmpty());
        byte[] negativeGeneration = encoded.clone();
        ByteBuffer.wrap(negativeGeneration).putLong(80, -1);
        assertTrue(BreedingTicketCodec.decode(negativeGeneration, 2, 32, 1024).isEmpty());
        byte[] invalidUtf8 = encoded.clone();
        invalidUtf8[120] = (byte) 0xff;
        assertTrue(BreedingTicketCodec.decode(invalidUtf8, 2, 32, 1024).isEmpty());
        byte[] duplicateLocus = encoded.clone();
        duplicateLocus[145] = 'x';
        assertTrue(BreedingTicketCodec.decode(duplicateLocus, 2, 32, 1024).isEmpty());
    }

    @Test
    void rejectsLimitsInsteadOfReturningPartialRecords() {
        var ticket = ticket();
        byte[] encoded = BreedingTicketCodec.encode(ticket, 2, 32, 1024).orElseThrow();
        assertTrue(BreedingTicketCodec.encode(ticket, 2, 32, encoded.length - 1).isEmpty());
        assertTrue(BreedingTicketCodec.decode(encoded, 2, 32, encoded.length - 1).isEmpty());
        assertTrue(BreedingTicketCodec.decode(encoded, 1, 32, 1024).isEmpty());
        assertTrue(BreedingTicketCodec.decode(encoded, 2, 9, 1024).isEmpty());
        assertTrue(BreedingTicketCodec.decode(null, 2, 32, 1024).isEmpty());
    }
}
