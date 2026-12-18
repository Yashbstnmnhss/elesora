package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LiquidJournalTest {
    private static final BlockPos LEFT = new BlockPos(-1, 30, 0);
    private static final BlockPos RIGHT = LEFT.east();
    private static final CompositionData A = new CompositionData("a", List.of(new ElementCount(0, 1, 1)));
    private static final ContentCell FULL = ContentCell.of(A, 4, 1, 325);
    private static final ContentCell LOW = ContentCell.of(A, 2, 0.5, 325);
    private static final ContentCell MID = ContentCell.of(A, 3, 0.75, 325);
    private static final LiquidJournal.State L = new LiquidJournal.State(1, 0, FULL);
    private static final LiquidJournal.State R = new LiquidJournal.State(1, 0, LOW);
    private static final BlockPos WEST = new BlockPos(-1, 30, -1);
    private static final BlockPos CENTER = WEST.east();
    private static final BlockPos EAST = CENTER.east();
    private static final CompositionData V0 = new CompositionData("A", List.of(new ElementCount(0, 0, 1)));
    private static final CompositionData V1 = new CompositionData("A2", List.of(new ElementCount(0, 1, 2)));
    private static final CompositionData W0 = new CompositionData("B", List.of(new ElementCount(1, 0, 1)));
    private static final double EPS = 1.0e-9;

    @TempDir Path dir;

    @Test
    void eitherChunkMayHaveReachedDiskFirst() {
        Path path = dir.resolve("flow.wal");
        long id = new LiquidJournal(path).commit(Map.of(LEFT, L, RIGHT, R), Map.of(LEFT, MID, RIGHT, MID));
        assertEquals(1, id);
        var done = new LiquidJournal.State(1, id, MID);
        for (int mask = 0; mask < 4; mask++) {
            var restart = new LiquidJournal(path);
            var right = restart.recover(RIGHT, (mask & 1) != 0 ? done : R);
            var left = restart.recover(LEFT, (mask & 2) != 0 ? done : L);
            assertEquals(done, left);
            assertEquals(done, right);
            assertEquals(6, left.cell().totalMoles() + right.cell().totalMoles());
            assertSame(left, restart.recover(LEFT, left));
        }
        var other = new LiquidJournal.State(2, 0, FULL);
        assertSame(other, new LiquidJournal(path).recover(LEFT, other));
        assertSame(R, new LiquidJournal(path).recover(LEFT, R));
    }

    @Test
    void compactionRequiresBothPersistedMembersAndPreservesSequence() throws IOException {
        Path path = dir.resolve("flow.wal");
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(Map.of(LEFT, L, RIGHT, R), Map.of(LEFT, MID, RIGHT, MID)));
        var middle = new LiquidJournal.State(1, 1, MID);
        assertEquals(2, journal.commit(Map.of(LEFT, middle, RIGHT, middle), Map.of(LEFT, FULL, RIGHT, LOW)));
        long size = Files.size(path);
        var restart = new LiquidJournal(path);
        restart.acknowledgeLoaded(LEFT, middle);
        restart.compact();
        assertEquals(size, Files.size(path));
        assertEquals(2, new LiquidJournal(path).recover(RIGHT, R).revision());
        restart.acknowledgeLoaded(RIGHT, middle);
        restart.compact();
        assertTrue(Files.size(path) < size);
        var compacted = new LiquidJournal(path);
        assertEquals(3, compacted.nextGeneration());
        assertEquals(new LiquidJournal.State(1, 2, LOW), compacted.recover(RIGHT, middle));
    }

    @Test
    void staleWriterCannotAppendOrTruncateANewerCommit() throws IOException {
        Path path = dir.resolve("flow.wal");
        var writer = new LiquidJournal(path);
        var stale = new LiquidJournal(path);
        var before = Map.of(LEFT, L, RIGHT, R);
        var after = Map.of(LEFT, MID, RIGHT, MID);
        assertEquals(1, writer.commit(before, after));
        byte[] original = Files.readAllBytes(path);
        assertEquals(0, writer.commit(before, after));
        assertEquals(0, stale.commit(before, after));
        assertArrayEquals(original, Files.readAllBytes(path));
    }

    @Test
    void laterConflictKeepsOriginalSnapshotWithoutPartialReplay() {
        Path path = dir.resolve("conflict.wal");
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(Map.of(LEFT, L), Map.of(LEFT, MID)));
        var changedAfterFirst = new LiquidJournal.State(1, 1, LOW);
        assertEquals(2, journal.commit(Map.of(LEFT, changedAfterFirst), Map.of(LEFT, FULL)));
        var restarted = new LiquidJournal(path);
        assertSame(L, restarted.recover(LEFT, L));
        assertEquals(new LiquidJournal.State(1, 2, FULL), restarted.recover(LEFT, changedAfterFirst));
    }

    @Test
    void groupRecoveryRequiresEveryMemberAndDoesNotPublishConflicts() {
        Path path = dir.resolve("group.wal");
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(Map.of(LEFT, L, RIGHT, R), Map.of(LEFT, MID, RIGHT, MID)));
        var restart = new LiquidJournal(path);
        var missing = restart.planRecovery(LEFT, Map.of(LEFT, L), 10);
        assertEquals(LiquidJournal.RecoveryStatus.MISSING, missing.status());
        assertEquals(List.of(RIGHT), missing.missing());
        assertTrue(missing.updates().isEmpty());
        var conflict = restart.planRecovery(LEFT, Map.of(LEFT, L, RIGHT,
                new LiquidJournal.State(1, 0, FULL)), 10);
        assertEquals(LiquidJournal.RecoveryStatus.CONFLICT, conflict.status());
        assertTrue(conflict.updates().isEmpty());
        var replaced = restart.planRecovery(LEFT, Map.of(LEFT, L, RIGHT,
                new LiquidJournal.State(2, 0, LOW)), 10);
        assertEquals(LiquidJournal.RecoveryStatus.CONFLICT, replaced.status());
        var ready = restart.planRecovery(LEFT, Map.of(LEFT, L, RIGHT,
                new LiquidJournal.State(1, 1, MID)), 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, ready.status());
        assertEquals(Map.of(LEFT, new LiquidJournal.State(1, 1, MID),
                RIGHT, new LiquidJournal.State(1, 1, MID)), ready.updates());
        var newerRoot = restart.planRecovery(RIGHT, Map.of(LEFT, L, RIGHT,
                new LiquidJournal.State(1, 1, MID)), 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, newerRoot.status());
        assertEquals(ready.updates(), newerRoot.updates());
        assertEquals(LiquidJournal.RecoveryStatus.BUDGET,
                restart.planRecovery(LEFT, Map.of(LEFT, L, RIGHT, R), 0).status());
    }

    @Test
    void groupRecoveryChecksConnectedFramesBeforePublishing() {
        Path path = dir.resolve("connected.wal");
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(Map.of(LEFT, L, RIGHT, R), Map.of(LEFT, MID, RIGHT, MID)));
        var leftAfter = new LiquidJournal.State(1, 1, MID);
        var other = LEFT.west();
        var newMember = new LiquidJournal.State(1, 0, LOW);
        assertEquals(2, journal.commit(Map.of(LEFT, leftAfter, other, newMember),
                Map.of(LEFT, FULL, other, MID)));
        var restart = new LiquidJournal(path);
        var incomplete = restart.planRecovery(RIGHT, Map.of(LEFT, L, RIGHT, R), 10);
        assertEquals(LiquidJournal.RecoveryStatus.MISSING, incomplete.status());
        assertEquals(List.of(other), incomplete.missing());
        var ready = restart.planRecovery(RIGHT, Map.of(LEFT, L, RIGHT, R, other, newMember), 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, ready.status());
        assertEquals(new LiquidJournal.State(1, 2, FULL), ready.updates().get(LEFT));
        assertEquals(new LiquidJournal.State(1, 1, MID), ready.updates().get(RIGHT));
        assertEquals(new LiquidJournal.State(1, 2, MID), ready.updates().get(other));
        assertEquals(LiquidJournal.RecoveryStatus.BUDGET,
                restart.planRecovery(RIGHT, Map.of(LEFT, L, RIGHT, R, other, newMember), 1).status());
    }

    @Test
    void incompleteFrameCannotAuthorizeEitherSide() throws IOException {
        Path path = dir.resolve("flow.wal");
        var before = Map.of(LEFT, L, RIGHT, R);
        var after = Map.of(LEFT, MID, RIGHT, MID);
        assertEquals(1, new LiquidJournal(path).commit(before, after));
        byte[] frame = Files.readAllBytes(path);
        for (int cut : List.of(0, 1, 15, 16, frame.length - 1)) {
            Files.write(path, Arrays.copyOf(frame, cut));
            var restart = new LiquidJournal(path);
            assertSame(L, restart.recover(LEFT, L));
            assertSame(R, restart.recover(RIGHT, R));
            assertEquals(1, restart.commit(before, after));
            assertEquals(MID, new LiquidJournal(path).recover(LEFT, L).cell());
        }
        frame[frame.length - 1] ^= 1;
        Files.write(path, frame);
        var broken = new LiquidJournal(path);
        assertSame(R, broken.recover(RIGHT, R));
        assertEquals(0, broken.commit(before, after));
        assertArrayEquals(frame, Files.readAllBytes(path));
    }

    @Test
    void mixedVariantsAcrossTwoChunksRecoverForEveryVersionMaskAndOrder() throws IOException {
        Path path = dir.resolve("variants.wal");
        ElementTable table = table();
        var before = beforeStates();
        var after = afterCells();
        assertEquals(1, new LiquidJournal(path).commit(before, after));
        List<BlockPos> positions = List.of(WEST, CENTER, EAST);
        var orders = orders(positions);
        double maxMol = 0.0;
        double maxVolume = 0.0;
        double maxHeat = 0.0;
        int rows = 0;
        for (int mask = 0; mask < 8; mask++) {
            for (List<BlockPos> order : orders) {
                var restart = new LiquidJournal(path);
                var delta = new double[3];
                for (BlockPos pos : order) {
                    boolean fresh = (mask & (1 << positions.indexOf(pos))) != 0;
                    var saved = fresh ? new LiquidJournal.State(1, 1, after.get(pos)) : before.get(pos);
                    var result = restart.recover(pos, saved);
                    assertEquals(new LiquidJournal.State(1, 1, after.get(pos)), result);
                    if (fresh) {
                        assertSame(saved, result);
                    }
                    var measured = check(table, after.get(pos), result.cell());
                    delta[0] = Math.max(delta[0], measured.mol());
                    delta[1] = Math.max(delta[1], measured.volume());
                    delta[2] = Math.max(delta[2], measured.heat());
                }
                maxMol = Math.max(maxMol, delta[0]);
                maxVolume = Math.max(maxVolume, delta[1]);
                maxHeat = Math.max(maxHeat, delta[2]);
                System.out.println("JOURNAL mask=" + Integer.toBinaryString(mask)
                        + " order=" + label(order)
                        + " result=OK dMol=" + delta[0] + " dVol=" + delta[1] + " dHeat=" + delta[2]);
                rows++;
            }
        }
        assertEquals(48, rows);
        assertEquals(0.0, maxMol, EPS);
        assertEquals(0.0, maxVolume, EPS);
        assertEquals(0.0, maxHeat, EPS);
    }

    @Test
    void truncatedSecondFrameLeavesFirstFrameRecoverable() throws IOException {
        Path path = dir.resolve("two.wal");
        ElementTable table = table();
        var before = beforeStates();
        var after = afterCells();
        List<BlockPos> positions = List.of(WEST, CENTER, EAST);
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(before, after));
        long firstEnd = Files.size(path);
        Map<BlockPos, LiquidJournal.State> secondBefore = new LinkedHashMap<>();
        for (BlockPos pos : positions) {
            secondBefore.put(pos, new LiquidJournal.State(1, 1, after.get(pos)));
        }
        Map<BlockPos, ContentCell> second = new LinkedHashMap<>();
        second.put(WEST, new ContentCell(1.0, mixed(0.4, 1.6, 0.0), 420.0));
        second.put(CENTER, new ContentCell(1.5, mixed(0.0, 0.5, 1.5), 440.0));
        second.put(EAST, new ContentCell(2.0, mixed(1.0, 0.0, 1.0), 460.0));
        assertEquals(2, journal.commit(secondBefore, second));
        byte[] full = Files.readAllBytes(path);
        int secondSize = full.length - (int) firstEnd;
        for (int extra : List.of(0, 1, 15, 16, 20, secondSize - 1)) {
            Files.write(path, Arrays.copyOf(full, (int) firstEnd + extra));
            var restart = new LiquidJournal(path);
            for (BlockPos pos : positions) {
                var delta = check(table, after.get(pos), restart.recover(pos, before.get(pos)).cell());
                assertEquals(0.0, delta.mol(), EPS);
                assertEquals(0.0, delta.volume(), EPS);
                assertEquals(0.0, delta.heat(), EPS);
                var savedSecond = new LiquidJournal.State(1, 2, second.get(pos));
                assertSame(savedSecond, restart.recover(pos, savedSecond));
            }
            assertEquals(2, restart.nextGeneration());
            System.out.println("TRUNC secondFrame extra=" + extra + " firstFrame=OK secondFrame=IGNORED");
        }
    }

    @Test
    void singleBitHeaderDamageBlocksFurtherAppends() throws IOException {
        Path path = dir.resolve("header.wal");
        var before = beforeStates();
        var after = afterCells();
        List<BlockPos> positions = List.of(WEST, CENTER, EAST);
        assertEquals(1, new LiquidJournal(path).commit(before, after));
        byte[] one = Files.readAllBytes(path);
        for (int headerByte : List.of(0, 1, 4, 8, 12)) {
            byte[] damaged = one.clone();
            damaged[headerByte] ^= 1;
            Files.write(path, damaged);
            var broken = new LiquidJournal(path);
            assertEquals(0, broken.commit(before, after));
            assertArrayEquals(damaged, Files.readAllBytes(path));
            for (BlockPos pos : positions) {
                assertSame(before.get(pos), broken.recover(pos, before.get(pos)));
            }
            System.out.println("HEADER firstFrame byte=" + headerByte + " appended=NO");
        }
        Files.write(path, one);
        Map<BlockPos, LiquidJournal.State> secondBefore = new LinkedHashMap<>();
        for (BlockPos pos : positions) {
            secondBefore.put(pos, new LiquidJournal.State(1, 1, after.get(pos)));
        }
        assertEquals(2, new LiquidJournal(path).commit(secondBefore, afterCells()));
        byte[] two = Files.readAllBytes(path);
        long secondStart = one.length;
        for (int headerByte : List.of(0, 4, 8, 12)) {
            int offset = (int) secondStart + headerByte;
            byte[] damaged = two.clone();
            damaged[offset] ^= 1;
            Files.write(path, damaged);
            var broken = new LiquidJournal(path);
            assertEquals(0, broken.commit(secondBefore, afterCells()));
            assertArrayEquals(damaged, Files.readAllBytes(path));
            System.out.println("HEADER secondFrame byte=" + headerByte + " appended=NO");
        }
    }

    private static Map<BlockPos, LiquidJournal.State> beforeStates() {
        Map<BlockPos, LiquidJournal.State> states = new LinkedHashMap<>();
        states.put(WEST, new LiquidJournal.State(1, 0, ContentCell.of(V0, 2.0, 1.0, 300.0)));
        states.put(CENTER, new LiquidJournal.State(1, 0, ContentCell.of(W0, 3.0, 1.5, 320.0)));
        states.put(EAST, new LiquidJournal.State(1, 0, ContentCell.of(V1, 4.0, 2.0, 340.0)));
        return states;
    }

    private static Map<BlockPos, ContentCell> afterCells() {
        Map<BlockPos, ContentCell> cells = new LinkedHashMap<>();
        cells.put(WEST, new ContentCell(1.0, mixed(1.2, 0.8, 0.0), 360.0));
        cells.put(CENTER, new ContentCell(1.5, mixed(0.0, 1.5, 1.0), 380.0));
        cells.put(EAST, new ContentCell(2.0, mixed(0.5, 0.5, 2.0), 400.0));
        return cells;
    }

    private static Map<CompositionData, Double> mixed(double v0, double v1, double w0) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        if (v0 > 0.0) {
            moles.put(V0, v0);
        }
        if (v1 > 0.0) {
            moles.put(V1, v1);
        }
        if (w0 > 0.0) {
            moles.put(W0, w0);
        }
        return moles;
    }

    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 5.0, 2.0, 4.0, 3.0, List.of(), false),
                new Element(1, 1, 2, "B", "b", 3, 5.0, 9.0, 6.0, 7.0, List.of(), false)));
    }

    private static List<List<BlockPos>> orders(List<BlockPos> positions) {
        List<List<BlockPos>> result = new ArrayList<>();
        for (int a = 0; a < positions.size(); a++) {
            for (int b = 0; b < positions.size(); b++) {
                for (int c = 0; c < positions.size(); c++) {
                    if (a != b && b != c && a != c) {
                        result.add(List.of(positions.get(a), positions.get(b), positions.get(c)));
                    }
                }
            }
        }
        return result;
    }

    private static String label(List<BlockPos> order) {
        StringBuilder value = new StringBuilder();
        for (BlockPos pos : order) {
            if (value.length() > 0) {
                value.append('<');
            }
            value.append(pos.getX());
        }
        return value.toString();
    }

    private static double weightedHeat(ElementTable table, ContentCell cell) {
        double heat = 0.0;
        for (var entry : cell.moles().entrySet()) {
            heat += entry.getValue() * HeatCapacity.of(table, entry.getKey()) * cell.temperature();
        }
        return heat;
    }

    private record Delta(double mol, double volume, double heat) {
    }

    private static Delta check(ElementTable table, ContentCell expected, ContentCell actual) {
        assertEquals(expected.moles().keySet(), actual.moles().keySet());
        double mol = 0.0;
        for (var entry : expected.moles().entrySet()) {
            double result = actual.moles().getOrDefault(entry.getKey(), 0.0);
            mol = Math.max(mol, Math.abs(entry.getValue() - result));
            assertEquals(entry.getValue(), result, EPS);
        }
        double volume = Math.abs(expected.volume() - actual.volume());
        assertEquals(expected.volume(), actual.volume(), EPS);
        for (var entry : expected.moles().entrySet()) {
            double expectedShare = expected.volume() * entry.getValue() / expected.totalMoles();
            double actualShare = actual.volume() * actual.moles().getOrDefault(entry.getKey(), 0.0)
                    / actual.totalMoles();
            volume = Math.max(volume, Math.abs(expectedShare - actualShare));
            assertEquals(expectedShare, actualShare, EPS);
        }
        assertEquals(expected.temperature(), actual.temperature(), EPS);
        double want = weightedHeat(table, expected);
        double got = weightedHeat(table, actual);
        double heat = Math.abs(want - got);
        assertEquals(want, got, Math.max(EPS, Math.abs(want) * 1.0e-12));
        assertEquals(HeatCapacity.of(table, actual) * actual.temperature(), got, EPS);
        return new Delta(mol, volume, heat);
    }
}
