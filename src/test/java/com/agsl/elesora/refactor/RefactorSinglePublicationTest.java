package com.agsl.elesora.refactor;

import com.agsl.elesora.rules.RulePublication;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorSinglePublicationTest {
    private static final int SLOTS = 6;

    private static RulePublication.Generation generation(long hash, long baseHash) {
        return new RulePublication.Generation(null, null, null,
                List.of(), List.of(), List.of(), hash, baseHash);
    }

    private static final class SlotWriter implements RulePublication.Writer {
        final List<AtomicReference<String>> slots = new ArrayList<>();
        int failAtCall = -1;
        int calls;

        SlotWriter() {
            for (int i = 0; i < SLOTS; i++) {
                slots.add(new AtomicReference<>("init"));
            }
        }

        @Override
        public void write(RulePublication.Generation value) {
            String label = value.contentHash() == 0L ? "old" : "new";
            for (int i = 0; i < SLOTS; i++) {
                calls++;
                if (calls == failAtCall) {
                    throw new IllegalStateException("last group failed");
                }
                slots.get(i).set(label);
            }
        }

        void assertAll(String expected) {
            for (AtomicReference<String> slot : slots) {
                assertEquals(expected, slot.get());
            }
        }
    }

    @Test
    void successfulPublishCapturesOneVersionAndCompletesOnce() {
        SlotWriter writer = new SlotWriter();
        AtomicInteger notifications = new AtomicInteger();
        RulePublication publication = new RulePublication(value -> notifications.incrementAndGet());

        RulePublication.Generation candidate = generation(42L, 0L);
        assertTrue(publication.publish(candidate, writer));
        assertSame(candidate, publication.current());
        assertEquals(42L, publication.contentHash());
        assertTrue(publication.current() != null);
        assertEquals(1, notifications.get());
        writer.assertAll("new");
    }

    @Test
    void lastGroupFailureLeavesPreviousGenerationVisible() {
        SlotWriter writer = new SlotWriter();
        AtomicInteger notifications = new AtomicInteger();
        RulePublication publication = new RulePublication(value -> notifications.incrementAndGet());

        RulePublication.Generation previous = generation(0L, 0L);
        RulePublication.Generation candidate = generation(1L, 0L);
        assertTrue(publication.publish(previous, writer));
        writer.assertAll("old");
        assertEquals(1, notifications.get());

        writer.failAtCall = SLOTS * 2;
        assertThrows(IllegalStateException.class, () -> publication.publish(candidate, writer));
        writer.failAtCall = -1;

        assertSame(previous, publication.current(), "failed generation became current");
        assertEquals(0L, publication.contentHash());
        writer.assertAll("old");
        assertEquals(1, notifications.get(), "completion ran for a failed generation");
    }

    @Test
    void reloadBetweenReadAndWriteCausesZeroWrites() {
        SlotWriter writer = new SlotWriter();
        AtomicInteger notifications = new AtomicInteger();
        RulePublication publication = new RulePublication(value -> notifications.incrementAndGet());

        RulePublication.Generation first = generation(10L, 0L);
        RulePublication.Generation interleaved = generation(20L, 10L);
        RulePublication.Generation stale = generation(15L, 10L);

        assertTrue(publication.publish(first, writer));
        assertTrue(publication.publish(interleaved, writer));
        int callsAfterInterleaved = writer.calls;

        assertFalse(publication.publish(stale, writer), "stale candidate was accepted");
        assertEquals(callsAfterInterleaved, writer.calls, "stale candidate wrote a holder");
        assertSame(interleaved, publication.current());
        assertEquals(2, notifications.get(), "stale candidate fired completion");
    }
}
