package com.agsl.elesora.materialize;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
    void boundaryRecordIdCurrentlyAcceptedWhenMissingOrString() {
        var history = history();
        var preset = Map.of(SLOT_OTHER, state("preset", 5));
        assertAll("boundary ids",
                () -> {
                    var missingWorld = history.three().copy();
                    entry(missingWorld, 2).remove("id");
                    var staged = new TreeMap<>(preset);
                    assertTrue(PlayerFluidExchange.plan(missingWorld, history.one(), staged, stateAt(1)),
                            "DEFECT for H1: missing final world id reads as 0 and plan returns true");
                    assertEquals(Map.of(SLOT_OTHER, state("preset", 5),
                            SLOT_A, state("A", 0), SLOT_B, state("B", 0)), staged);
                },
                () -> {
                    var wrongWorld = history.three().copy();
                    entry(wrongWorld, 2).putString("id", "3");
                    var staged = new TreeMap<>(preset);
                    assertTrue(PlayerFluidExchange.plan(wrongWorld, history.one(), staged, stateAt(1)),
                            "DEFECT for H1: string final world id reads as 0 and plan returns true");
                    assertEquals(Map.of(SLOT_OTHER, state("preset", 5),
                            SLOT_A, state("A", 0), SLOT_B, state("B", 0)), staged);
                },
                () -> {
                    var wrongIntWorld = history.three().copy();
                    entry(wrongIntWorld, 2).putInt("id", 3);
                    assertRejected(wrongIntWorld, history.one(), stateAt(1), preset);
                },
                () -> {
                    var missingLocal = history.one().copy();
                    entry(missingLocal, 0).remove("id");
                    var staged = new TreeMap<>(preset);
                    assertTrue(PlayerFluidExchange.plan(history.three(), missingLocal, staged, stateAt(0)),
                            "DEFECT for H1: missing final local id reads as 0 and plan returns true");
                    assertEquals(Map.of(SLOT_OTHER, state("preset", 5),
                            SLOT_A, state("A", 3), SLOT_B, state("B", 3)), staged);
                },
                () -> {
                    var wrongLocal = history.one().copy();
                    entry(wrongLocal, 0).putString("id", "1");
                    var staged = new TreeMap<>(preset);
                    assertTrue(PlayerFluidExchange.plan(history.three(), wrongLocal, staged, stateAt(0)),
                            "DEFECT for H1: string final local id reads as 0 and plan returns true");
                    assertEquals(Map.of(SLOT_OTHER, state("preset", 5),
                            SLOT_A, state("A", 3), SLOT_B, state("B", 3)), staged);
                });
    }
}
