package com.agsl.elesora.materialize;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1DropExchangePlanTest {
    private static final int SLOT_A = 2;
    private static final int SLOT_B = 27;
    private static final int SLOT_OTHER = 7;

    private record History(CompoundTag one, CompoundTag two, CompoundTag three) {
    }

    private static CompoundTag state(String slot, int generation) {
        var tag = new CompoundTag();
        tag.putString("slot", slot);
        tag.putInt("generation", generation);
        return tag;
    }

    private static CompoundTag change(int slot, CompoundTag before, CompoundTag after) {
        var tag = new CompoundTag();
        tag.putInt("slot", slot);
        tag.put("before", before.copy());
        tag.put("after", after.copy());
        return tag;
    }

    private static ListTag changes(CompoundTag... changes) {
        var list = new ListTag();
        for (var change : changes) {
            list.add(change);
        }
        return list;
    }

    private static CompoundTag append(CompoundTag history, ListTag changes) {
        return PlayerFluidExchange.append(history, changes);
    }

    private static History history() {
        var a0 = state("A", 0);
        var a1 = state("A", 1);
        var a2 = state("A", 2);
        var a3 = state("A", 3);
        var b0 = state("B", 0);
        var b1 = state("B", 1);
        var b2 = state("B", 2);
        var b3 = state("B", 3);
        var one = append(new CompoundTag(), changes(
                change(SLOT_B, b0, b1),
                change(SLOT_A, a0, a1)));
        var two = append(one, changes(
                change(SLOT_A, a1, a2),
                change(SLOT_B, b1, b2)));
        var three = append(two, changes(
                change(SLOT_B, b2, b3),
                change(SLOT_A, a2, a3)));
        return new History(one, two, three);
    }

    private static ListTag entries(CompoundTag history) {
        return history.getList("entries", Tag.TAG_COMPOUND);
    }

    private static CompoundTag entry(CompoundTag history, int index) {
        return entries(history).getCompound(index);
    }

    private static IntFunction<CompoundTag> stateAt(int generation) {
        return index -> switch (index) {
            case SLOT_A -> state("A", generation);
            case SLOT_B -> state("B", generation);
            default -> null;
        };
    }

    private static void assertRejected(CompoundTag world, CompoundTag local,
                                       IntFunction<CompoundTag> read, Map<Integer, CompoundTag> preset) {
        var staged = new TreeMap<>(preset);
        assertFalse(PlayerFluidExchange.plan(world, local, staged, read));
        assertEquals(preset, staged);
    }

    private static void assertRejectedEmpty(CompoundTag world, CompoundTag local,
                                            IntFunction<CompoundTag> read) {
        var staged = new TreeMap<Integer, CompoundTag>();
        assertFalse(PlayerFluidExchange.plan(world, local, staged, read));
        assertTrue(staged.isEmpty());
    }

    @Test
    void interleavedTwoSlotJournalPlansForwardAndBackward() {
        var history = history();
        var forward = new TreeMap<Integer, CompoundTag>();
        var forwardReads = new ArrayList<Integer>();
        assertTrue(PlayerFluidExchange.plan(history.three(), history.one(), forward, index -> {
            forwardReads.add(index);
            return stateAt(1).apply(index);
        }));
        assertEquals(Map.of(SLOT_A, state("A", 3), SLOT_B, state("B", 3)), forward);
        assertEquals(List.of(SLOT_A, SLOT_B), forwardReads);

        var backward = new TreeMap<Integer, CompoundTag>();
        var backwardReads = new ArrayList<Integer>();
        assertTrue(PlayerFluidExchange.plan(history.one(), history.three(), backward, index -> {
            backwardReads.add(index);
            return stateAt(3).apply(index);
        }));
        assertEquals(Map.of(SLOT_A, state("A", 1), SLOT_B, state("B", 1)), backward);
        assertEquals(List.of(SLOT_B, SLOT_A), backwardReads);
    }

    @Test
    void replayedRowsRequireLongIdsAndUniqueSlots() {
        var history = history();
        var preset = Map.of(SLOT_OTHER, state("preset", 5));
        var readOne = stateAt(1);
        var readThree = stateAt(3);

        var missingForward = history.three().copy();
        entry(missingForward, 1).remove("id");
        assertRejected(missingForward, history.one(), readOne, preset);
        assertRejectedEmpty(missingForward, history.one(), readOne);

        for (Consumer<CompoundTag> corrupt : List.<Consumer<CompoundTag>>of(
                row -> row.putInt("id", 2),
                row -> row.putString("id", "2"),
                row -> row.putDouble("id", 2.0))) {
            var bad = history.three().copy();
            corrupt.accept(entry(bad, 1));
            assertRejected(bad, history.one(), readOne, preset);
        }

        var missingBackward = history.three().copy();
        entry(missingBackward, 1).remove("id");
        assertRejected(history.one(), missingBackward, readThree, preset);

        var duplicate = history.three().copy();
        var slots = entry(duplicate, 1).getList("slots", Tag.TAG_COMPOUND);
        slots.set(1, change(SLOT_A, state("A", 1), state("A", 99)));
        assertRejected(duplicate, history.one(), readOne, preset);
        assertRejectedEmpty(duplicate, history.one(), readOne);

        var duplicateBackward = history.three().copy();
        var backwardSlots = entry(duplicateBackward, 2).getList("slots", Tag.TAG_COMPOUND);
        backwardSlots.set(1, change(SLOT_B, state("B", 2), state("B", 98)));
        assertRejected(history.one(), duplicateBackward, readThree, preset);
    }

    @Test
    void failedPlanKeepsPresetAndEmptyPlansUnchanged() {
        var history = history();
        var preset = Map.of(SLOT_OTHER, state("preset", 5), 9, state("second", 2));
        var readOne = stateAt(1);

        var lateFailure = history.three().copy();
        var lateSlots = entry(lateFailure, 2).getList("slots", Tag.TAG_COMPOUND);
        lateSlots.set(1, change(SLOT_B, state("B", 2), state("B", 98)));
        assertRejected(lateFailure, history.one(), readOne, preset);
        assertRejectedEmpty(lateFailure, history.one(), readOne);

        var gap = history.three().copy();
        entry(gap, 2).putLong("id", 5L);
        assertRejected(gap, history.one(), readOne, preset);
        assertRejectedEmpty(gap, history.one(), readOne);
    }

    @Test
    void movedSlotIsAConflictBecauseTheOriginalSlotIsEmpty() {
        var history = history();
        var preset = Map.of(SLOT_OTHER, state("preset", 5));
        var staged = new TreeMap<>(preset);
        assertFalse(PlayerFluidExchange.plan(history.three(), history.one(), staged, index -> {
            if (index == SLOT_A) {
                return null;
            }
            return stateAt(1).apply(index);
        }));
        assertEquals(preset, staged);
    }

    @Test
    void changedOriginalSlotValueIsAConflict() {
        var history = history();
        var preset = Map.of(SLOT_OTHER, state("preset", 5));
        var staged = new TreeMap<>(preset);
        assertFalse(PlayerFluidExchange.plan(history.three(), history.one(), staged,
                index -> index == SLOT_A ? state("A", 42) : stateAt(1).apply(index)));
        assertEquals(preset, staged);
    }

    @Test
    void boundaryRecordIdMustBeLongOnBothSides() {
        var history = history();
        var preset = Map.of(SLOT_OTHER, state("preset", 5));
        assertAll("boundary ids",
                () -> {
                    var missingWorld = history.three().copy();
                    entry(missingWorld, 2).remove("id");
                    assertRejected(missingWorld, history.one(), stateAt(1), preset);
                },
                () -> {
                    var wrongWorld = history.three().copy();
                    entry(wrongWorld, 2).putString("id", "3");
                    assertRejected(wrongWorld, history.one(), stateAt(1), preset);
                },
                () -> {
                    var wrongIntWorld = history.three().copy();
                    entry(wrongIntWorld, 2).putInt("id", 3);
                    assertRejected(wrongIntWorld, history.one(), stateAt(1), preset);
                },
                () -> {
                    var missingLocal = history.one().copy();
                    entry(missingLocal, 0).remove("id");
                    assertRejected(history.three(), missingLocal, stateAt(0), preset);
                },
                () -> {
                    var wrongLocal = history.one().copy();
                    entry(wrongLocal, 0).putString("id", "1");
                    assertRejected(history.three(), wrongLocal, stateAt(0), preset);
                },
                () -> {
                    var zeroWorld = history.three().copy();
                    entry(zeroWorld, 2).putLong("id", 0L);
                    assertRejected(zeroWorld, history.one(), stateAt(1), preset);
                },
                () -> {
                    var invalidList = new CompoundTag();
                    invalidList.putString("entries", "corrupt");
                    assertRejected(invalidList, history.one(), stateAt(1), preset);
                    assertRejected(history.three(), invalidList, stateAt(0), preset);
                },
                () -> {
                    var missingList = new CompoundTag();
                    missingList.putLong("id", 3L);
                    assertRejected(missingList, history.one(), stateAt(1), preset);
                });
    }

    @Test
    void emptyHistoryIsAValidBoundaryAndPlansBothDirections() {
        var history = history();
        var empty = new CompoundTag();
        var emptyEntries = new CompoundTag();
        emptyEntries.put("entries", new ListTag());
        var preset = Map.of(SLOT_OTHER, state("preset", 5));
        var forward = new TreeMap<>(preset);
        assertTrue(PlayerFluidExchange.plan(history.one(), empty, forward, stateAt(0)));
        assertEquals(Map.of(SLOT_A, state("A", 1), SLOT_B, state("B", 1), SLOT_OTHER, state("preset", 5)),
                forward);
        var backward = new TreeMap<Integer, CompoundTag>();
        assertTrue(PlayerFluidExchange.plan(emptyEntries, history.one(), backward, stateAt(1)));
        assertEquals(Map.of(SLOT_A, state("A", 0), SLOT_B, state("B", 0)), backward);
        var unchanged = new TreeMap<>(preset);
        assertFalse(PlayerFluidExchange.plan(empty, emptyEntries, unchanged, index -> {
            throw new AssertionError("empty history must not read slots");
        }));
        assertEquals(preset, unchanged);
        assertEquals(1L, entry(append(empty, changes(change(SLOT_A, state("A", 0), state("A", 1)))), 0)
                .getLong("id"));
        assertEquals(1L, entry(append(emptyEntries, changes(change(SLOT_A, state("A", 0), state("A", 1)))), 0)
                .getLong("id"));
    }

    @Test
    void nonPositiveIdsAreRejectedAndMaxLongBoundaryIsReadOnly() {
        var history = history();
        var preset = Map.of(SLOT_OTHER, state("preset", 5));
        for (long invalid : List.of(0L, -1L, Long.MIN_VALUE)) {
            var badWorld = history.three().copy();
            entry(badWorld, 2).putLong("id", invalid);
            assertRejected(badWorld, history.one(), stateAt(1), preset);
            assertRejectedEmpty(badWorld, history.one(), stateAt(1));
            var badLocal = history.one().copy();
            entry(badLocal, 0).putLong("id", invalid);
            assertRejected(history.three(), badLocal, stateAt(0), preset);
        }
        var badMiddle = history.three().copy();
        entry(badMiddle, 1).putLong("id", -7L);
        assertRejected(badMiddle, history.one(), stateAt(1), preset);

        var nearMax = history.one().copy();
        entry(nearMax, 0).putLong("id", Long.MAX_VALUE - 1);
        var maxWorld = nearMax.copy();
        var maxRow = new CompoundTag();
        maxRow.putLong("id", Long.MAX_VALUE);
        maxRow.put("slots", changes(change(SLOT_A, state("A", 1), state("A", 2))));
        entries(maxWorld).add(maxRow);
        var forward = new TreeMap<>(preset);
        assertTrue(PlayerFluidExchange.plan(maxWorld, nearMax, forward, stateAt(1)));
        assertEquals(Map.of(SLOT_A, state("A", 2), SLOT_OTHER, state("preset", 5)), forward);
        var backward = new TreeMap<Integer, CompoundTag>();
        assertTrue(PlayerFluidExchange.plan(nearMax, maxWorld, backward, stateAt(2)));
        assertEquals(Map.of(SLOT_A, state("A", 1)), backward);
        assertThrows(ArithmeticException.class,
                () -> append(maxWorld, changes(change(SLOT_A, state("A", 2), state("A", 3)))));
        assertEquals(2, entries(maxWorld).size());
        assertEquals(Long.MAX_VALUE, entry(maxWorld, 1).getLong("id"));
    }

    @Test
    void malformedHistoryListElementTypesAreRejectedWithoutStaging() {
        var history = history();
        var preset = Map.of(SLOT_OTHER, state("preset", 5));
        var badEntries = new CompoundTag();
        var strings = new ListTag();
        strings.add(StringTag.valueOf("corrupt"));
        badEntries.put("entries", strings);
        assertRejected(badEntries, history.one(), stateAt(1), preset);
        assertRejectedEmpty(badEntries, history.one(), stateAt(1));
        assertRejected(history.three(), badEntries, stateAt(0), preset);

        var corruptSlots = history.one().copy();
        entry(corruptSlots, 0).putString("slots", "corrupt");
        assertRejected(corruptSlots, new CompoundTag(), stateAt(0), preset);
        assertRejected(new CompoundTag(), corruptSlots, stateAt(1), preset);
        var emptySlots = history.one().copy();
        entry(emptySlots, 0).put("slots", new ListTag());
        assertRejected(emptySlots, new CompoundTag(), stateAt(0), preset);
        assertRejected(new CompoundTag(), emptySlots, stateAt(1), preset);
    }
}
