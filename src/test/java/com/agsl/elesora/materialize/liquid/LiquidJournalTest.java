package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.zip.CRC32C;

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
    private static final BlockPos NEG_A = new BlockPos(-3000000, -64, -3000000);
    private static final BlockPos NEG_B = NEG_A.east();
    private static final BlockPos NEG_C = new BlockPos(-3000000, 319, -2999999);
    private static final CompositionData V0 = new CompositionData("A", List.of(new ElementCount(0, 0, 1)));
    private static final CompositionData V1 = new CompositionData("A2", List.of(new ElementCount(0, 1, 2)));
    private static final CompositionData W0 = new CompositionData("B", List.of(new ElementCount(1, 0, 1)));
    private static final double EPS = 1.0e-9;

    @TempDir Path dir;

    @Test
    void acknowledgedMemberStillFindsUnconfirmedTransactionPeers() throws IOException {
        Path path = dir.resolve("acknowledged-root.wal");
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(Map.of(LEFT, L, RIGHT, R), Map.of(LEFT, MID, RIGHT, MID)));
        var done = new LiquidJournal.State(1, 1, MID);
        var restart = new LiquidJournal(path);
        restart.acknowledgeLoaded(LEFT, done);
        var missing = restart.planRecovery(LEFT, Map.of(LEFT, done), 10);
        assertEquals(LiquidJournal.RecoveryStatus.MISSING, missing.status());
        assertEquals(List.of(RIGHT), missing.missing());
        assertTrue(missing.updates().isEmpty());
        var ready = restart.planRecovery(LEFT, Map.of(LEFT, done, RIGHT, R), 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, ready.status());
        assertEquals(done, ready.updates().get(LEFT));
        assertEquals(done, ready.updates().get(RIGHT));
        restart.acknowledgeLoaded(RIGHT, done);
        assertEquals(LiquidJournal.RecoveryStatus.READY,
                restart.planRecovery(LEFT, Map.of(LEFT, done), 10).status());
        restart.compact();
        assertEquals(LiquidJournal.RecoveryStatus.READY,
                restart.planRecovery(LEFT, Map.of(LEFT, done), 10).status());
    }

    @Test
    void invalidAcknowledgementsDoNotReleaseHistoryOrUnconfirmedPeers() {
        Path path = dir.resolve("ack-bounds.wal");
        assertEquals(1, new LiquidJournal(path).commit(Map.of(LEFT, L, RIGHT, R),
                Map.of(LEFT, MID, RIGHT, MID)));
        var restart = new LiquidJournal(path);
        var done = new LiquidJournal.State(1, 1, MID);
        restart.acknowledgeLoaded(LEFT, new LiquidJournal.State(1, 2, MID));
        assertEquals(done, restart.recover(LEFT, L));
        restart.acknowledgeLoaded(LEFT, new LiquidJournal.State(2, 1, MID));
        assertEquals(done, restart.recover(LEFT, L));
        restart.acknowledgeLoaded(LEFT, new LiquidJournal.State(1, 0, MID));
        assertEquals(done, restart.recover(LEFT, L));
        restart.acknowledgeLoaded(LEFT, done);
        assertEquals(L, restart.recover(LEFT, L));
        var missing = restart.planRecovery(LEFT, Map.of(LEFT, done), 10);
        assertEquals(LiquidJournal.RecoveryStatus.MISSING, missing.status());
        assertEquals(List.of(RIGHT), missing.missing());
        assertTrue(missing.updates().isEmpty());
        restart.acknowledgeLoaded(RIGHT, done);
        var ready = restart.planRecovery(LEFT, Map.of(LEFT, done), 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, ready.status());
        assertEquals(Map.of(LEFT, done), ready.updates());
    }

    @Test
    void validChecksumDoesNotMakeMalformedTransactionFieldsRecoverable() throws IOException {
        Path path = dir.resolve("malformed-fields.wal");
        assertEquals(1, new LiquidJournal(path).commit(Map.of(LEFT, L, RIGHT, R),
                Map.of(LEFT, MID, RIGHT, MID)));
        byte[] original = Files.readAllBytes(path);
        List<Consumer<CompoundTag>> mutations = List.of(
                frame -> frame.putString("id", "1"),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0).remove("pos"),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0).putString("generation", "1"),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0).remove("previous"),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0).remove("before"),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("before").remove("species"),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("after").getList("species", Tag.TAG_COMPOUND)
                        .getCompound(0).remove("moles"),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("after").getList("species", Tag.TAG_COMPOUND)
                        .getCompound(0).getList("counts", Tag.TAG_COMPOUND).getCompound(0).remove("count"),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("before").putDouble("volume", Double.NaN),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("before").putDouble("volume", 2.0),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("before").putDouble("temperature", Double.POSITIVE_INFINITY),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("before").getList("species", Tag.TAG_COMPOUND)
                        .getCompound(0).putDouble("moles", Double.NaN),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("before").getList("species", Tag.TAG_COMPOUND)
                        .getCompound(0).putDouble("moles", -1.0),
                frame -> frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                        .getCompound("before").getList("species", Tag.TAG_COMPOUND)
                        .getCompound(0).getList("counts", Tag.TAG_COMPOUND).getCompound(0).putInt("count", 0),
                frame -> {
                    var species = frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                            .getCompound("before").getList("species", Tag.TAG_COMPOUND);
                    species.add(species.getCompound(0).copy());
                },
                frame -> {
                    var counts = frame.getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                            .getCompound("before").getList("species", Tag.TAG_COMPOUND)
                            .getCompound(0).getList("counts", Tag.TAG_COMPOUND);
                    counts.add(counts.getCompound(0).copy());
                });
        for (var mutation : mutations) {
            CompoundTag frame;
            try (var input = new DataInputStream(new ByteArrayInputStream(original, 16, original.length - 16))) {
                frame = NbtIo.read(input, NbtAccounter.create(16L << 20));
            }
            mutation.accept(frame);
            var bytes = new ByteArrayOutputStream();
            try (var output = new DataOutputStream(bytes)) {
                NbtIo.write(frame, output);
            }
            byte[] payload = bytes.toByteArray();
            var crc = new CRC32C();
            crc.update(payload);
            try (var output = new DataOutputStream(Files.newOutputStream(path))) {
                output.writeInt(0x454C4A31);
                output.writeInt(payload.length);
                output.writeInt(~payload.length);
                output.writeInt((int) crc.getValue());
                output.write(payload);
            }
            byte[] corrupted = Files.readAllBytes(path);
            var restart = new LiquidJournal(path);
            var plan = restart.planRecovery(LEFT, Map.of(LEFT, L, RIGHT, R), 10);
            assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, plan.status());
            assertTrue(plan.updates().isEmpty());
            assertSame(L, restart.recover(LEFT, L));
            assertEquals(0, restart.commit(Map.of(LEFT, L, RIGHT, R), Map.of(LEFT, MID, RIGHT, MID)));
            assertArrayEquals(corrupted, Files.readAllBytes(path));
        }
    }

    @Test
    void malformedFrameHeaderSizesAndInverseAreRejected() throws IOException {
        Path path = dir.resolve("bad-frame-size.wal");
        int[][] headers = {
                {0, ~0},
                {-1, ~-1},
                {(4 << 20) + 1, ~((4 << 20) + 1)},
                {16, 0}
        };
        for (int[] header : headers) {
            try (var output = new DataOutputStream(Files.newOutputStream(path))) {
                output.writeInt(0x454C4A31);
                output.writeInt(header[0]);
                output.writeInt(header[1]);
                output.writeInt(0);
            }
            byte[] original = Files.readAllBytes(path);
            var damaged = new LiquidJournal(path);
            var plan = damaged.planRecovery(LEFT, Map.of(LEFT, L), 10);
            assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, plan.status());
            assertTrue(plan.updates().isEmpty());
            assertTrue(plan.missing().isEmpty());
            assertSame(L, damaged.recover(LEFT, L));
            assertEquals(0, damaged.commit(Map.of(LEFT, L), Map.of(LEFT, MID)));
            assertArrayEquals(original, Files.readAllBytes(path));
        }
    }

    @Test
    void rejectsInvalidCellsBeforeWritingTheJournal() throws IOException {
        Path path = dir.resolve("invalid-before-write.wal");
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(Map.of(LEFT, L, RIGHT, R), Map.of(LEFT, MID, RIGHT, MID)));
        byte[] original = Files.readAllBytes(path);
        var invalid = new ContentCell(0.5, Map.of(A, Double.POSITIVE_INFINITY), 325);
        var before = Map.of(LEFT, new LiquidJournal.State(1, 1, MID),
                RIGHT, new LiquidJournal.State(1, 1, MID));
        assertEquals(0, journal.commit(before, Map.of(LEFT, invalid, RIGHT, MID)));
        assertArrayEquals(original, Files.readAllBytes(path));
        assertEquals(2, journal.commit(before, Map.of(LEFT, FULL, RIGHT, LOW)));
    }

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
    void emptyRecipientIsARecoverableBeforeState() {
        Path path = dir.resolve("empty-recipient.wal");
        var empty = new LiquidJournal.State(1, 0, ContentCell.EMPTY);
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(Map.of(LEFT, L, RIGHT, empty), Map.of(LEFT, LOW, RIGHT, LOW)));
        var restart = new LiquidJournal(path);
        var newerLeft = new LiquidJournal.State(1, 1, LOW);
        var planned = restart.planRecovery(RIGHT, Map.of(LEFT, newerLeft, RIGHT, empty), 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, planned.status());
        assertEquals(new LiquidJournal.State(1, 1, LOW), planned.updates().get(RIGHT));
        assertEquals(newerLeft, planned.updates().get(LEFT));
        assertEquals(new LiquidJournal.State(1, 1, LOW), restart.recover(RIGHT, empty));
        assertEquals(LiquidJournal.RecoveryStatus.MISSING,
                restart.planRecovery(RIGHT, Map.of(RIGHT, empty), 10).status());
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

    @Test
    void planRecoveryCoversThreeCellsFramesDiskMasksAndMapOrders() {
        Path path = dir.resolve("plan-three.wal");
        List<BlockPos> positions = List.of(WEST, CENTER, EAST);
        Map<BlockPos, LiquidJournal.State> oldStates = beforeStates();
        Map<BlockPos, ContentCell> firstCells = afterCells();
        Map<BlockPos, ContentCell> secondCells = new LinkedHashMap<>();
        secondCells.put(WEST, new ContentCell(1.25, mixed(0.7, 1.1, 0.4), 470.0));
        secondCells.put(CENTER, new ContentCell(0.75, mixed(1.3, 0.2, 0.9), 490.0));
        secondCells.put(EAST, new ContentCell(2.5, mixed(0.1, 1.4, 1.2), 510.0));
        var journal = new LiquidJournal(path);
        Map<BlockPos, LiquidJournal.State> middleStates = advanceStates(firstCells, 1, positions);
        Map<BlockPos, LiquidJournal.State> finalStates = advanceStates(secondCells, 2, positions);
        assertEquals(1, journal.commit(oldStates, firstCells));
        assertEquals(2, journal.commit(middleStates, secondCells));
        int checked = 0;
        for (int mask = 0; mask < 27; mask++) {
            Map<BlockPos, LiquidJournal.State> disk = new LinkedHashMap<>();
            int code = mask;
            for (BlockPos pos : positions) {
                int choice = code % 3;
                code /= 3;
                LiquidJournal.State state = switch (choice) {
                    case 0 -> oldStates.get(pos);
                    case 1 -> middleStates.get(pos);
                    default -> finalStates.get(pos);
                };
                disk.put(pos, state);
            }
            for (BlockPos root : positions) {
                for (var variant : mapVariants(disk, positions)) {
                    var plan = new LiquidJournal(path).planRecovery(root, variant, 10);
                    assertEquals(LiquidJournal.RecoveryStatus.READY, plan.status());
                    assertEquals(finalStates, plan.updates());
                    assertTrue(plan.missing().isEmpty());
                    checked++;
                }
            }
        }
        assertEquals(27 * 3 * 4, checked);
        System.out.println("PLAN threeCells frames=2 diskCombinations=27 checked=" + checked);
    }

    @Test
    void planRecoveryFailureStatusesNeverReturnUpdates() throws IOException {
        Path path = dir.resolve("plan-status.wal");
        List<BlockPos> positions = List.of(NEG_A, NEG_B, NEG_C);
        Map<BlockPos, LiquidJournal.State> oldStates = new LinkedHashMap<>();
        oldStates.put(NEG_A, new LiquidJournal.State(1, 0, ContentCell.of(V0, 2.0, 1.0, 300.0)));
        oldStates.put(NEG_B, new LiquidJournal.State(1, 0, ContentCell.of(V1, 3.0, 1.5, 320.0)));
        oldStates.put(NEG_C, new LiquidJournal.State(1, 0, ContentCell.of(W0, 4.0, 2.0, 340.0)));
        Map<BlockPos, ContentCell> after = new LinkedHashMap<>();
        after.put(NEG_A, new ContentCell(1.0, mixed(1.2, 0.8, 0.0), 360.0));
        after.put(NEG_B, new ContentCell(1.5, mixed(0.0, 1.5, 1.0), 380.0));
        after.put(NEG_C, new ContentCell(2.0, mixed(0.5, 0.5, 2.0), 400.0));
        assertEquals(1, new LiquidJournal(path).commit(oldStates, after));
        var restart = new LiquidJournal(path);
        var ready = restart.planRecovery(NEG_A, oldStates, 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, ready.status());
        assertEquals(advanceStates(after, 1, positions), ready.updates());
        Map<BlockPos, LiquidJournal.State> noRoot = new LinkedHashMap<>();
        noRoot.put(NEG_B, oldStates.get(NEG_B));
        noRoot.put(NEG_C, oldStates.get(NEG_C));
        var unavailableRoot = restart.planRecovery(NEG_A, noRoot, 10);
        assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, unavailableRoot.status());
        assertTrue(unavailableRoot.updates().isEmpty());
        Map<BlockPos, LiquidJournal.State> missingOne = new LinkedHashMap<>();
        missingOne.put(NEG_A, oldStates.get(NEG_A));
        missingOne.put(NEG_B, oldStates.get(NEG_B));
        var missing = restart.planRecovery(NEG_A, missingOne, 10);
        assertEquals(LiquidJournal.RecoveryStatus.MISSING, missing.status());
        assertEquals(List.of(NEG_C), missing.missing());
        assertTrue(missing.updates().isEmpty());
        Map<BlockPos, LiquidJournal.State> wrongCell = new LinkedHashMap<>(oldStates);
        wrongCell.put(NEG_C, new LiquidJournal.State(1, 0, ContentCell.of(V0, 1.0, 0.5, 300.0)));
        var conflictCell = restart.planRecovery(NEG_A, wrongCell, 10);
        assertEquals(LiquidJournal.RecoveryStatus.CONFLICT, conflictCell.status());
        assertTrue(conflictCell.updates().isEmpty());
        Map<BlockPos, LiquidJournal.State> replacedMember = new LinkedHashMap<>(oldStates);
        replacedMember.put(NEG_C, new LiquidJournal.State(2, 0, oldStates.get(NEG_C).cell()));
        var conflictGeneration = restart.planRecovery(NEG_A, replacedMember, 10);
        assertEquals(LiquidJournal.RecoveryStatus.CONFLICT, conflictGeneration.status());
        assertTrue(conflictGeneration.updates().isEmpty());
        var budget = restart.planRecovery(NEG_A, oldStates, 0);
        assertEquals(LiquidJournal.RecoveryStatus.BUDGET, budget.status());
        assertTrue(budget.updates().isEmpty());
        var nullRoot = restart.planRecovery(null, oldStates, 10);
        assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, nullRoot.status());
        assertTrue(nullRoot.updates().isEmpty());
        var nullAvailable = restart.planRecovery(NEG_A, null, 10);
        assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, nullAvailable.status());
        assertTrue(nullAvailable.updates().isEmpty());
        byte[] valid = Files.readAllBytes(path);
        Path damaged = dir.resolve("plan-status-damaged.wal");
        byte[] badPayload = valid.clone();
        badPayload[badPayload.length - 1] ^= 1;
        Files.write(damaged, badPayload);
        var unavailablePayload = new LiquidJournal(damaged).planRecovery(NEG_A, oldStates, 10);
        assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, unavailablePayload.status());
        assertTrue(unavailablePayload.updates().isEmpty());
        for (int offset : List.of(0, 4, 8, 12)) {
            byte[] badHeader = valid.clone();
            badHeader[offset] ^= 1;
            Files.write(damaged, badHeader);
            var unavailableHeader = new LiquidJournal(damaged).planRecovery(NEG_A, oldStates, 10);
            assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, unavailableHeader.status());
            assertTrue(unavailableHeader.updates().isEmpty());
        }
        System.out.println("PLAN failures missing=" + missing.missing() + " conflictGen=" + conflictGeneration.status()
                + " budget=" + budget.status() + " unavailable=" + unavailablePayload.status());
    }

    @Test
    void planRecoverySamePositionGenerationReplacement() {
        Path path = dir.resolve("plan-generation.wal");
        var journal = new LiquidJournal(path);
        Map<BlockPos, LiquidJournal.State> old = new LinkedHashMap<>();
        old.put(NEG_A, new LiquidJournal.State(1, 0, ContentCell.of(V0, 2.0, 1.0, 300.0)));
        old.put(NEG_B, new LiquidJournal.State(1, 0, ContentCell.of(V1, 3.0, 1.5, 320.0)));
        Map<BlockPos, ContentCell> oldAfter = new LinkedHashMap<>();
        oldAfter.put(NEG_A, new ContentCell(1.0, mixed(1.2, 0.8, 0.0), 360.0));
        oldAfter.put(NEG_B, new ContentCell(1.5, mixed(0.0, 1.5, 1.0), 380.0));
        assertEquals(1, journal.commit(old, oldAfter));
        Map<BlockPos, LiquidJournal.State> newGen = new LinkedHashMap<>();
        newGen.put(NEG_A, new LiquidJournal.State(2, 0, ContentCell.of(W0, 5.0, 2.5, 350.0)));
        Map<BlockPos, ContentCell> newAfter = new LinkedHashMap<>();
        newAfter.put(NEG_A, new ContentCell(2.0, mixed(0.0, 0.0, 2.0), 420.0));
        assertEquals(2, journal.commit(newGen, newAfter));
        var restart = new LiquidJournal(path);
        Map<BlockPos, LiquidJournal.State> oldMid = new LinkedHashMap<>();
        oldMid.put(NEG_A, new LiquidJournal.State(1, 1, oldAfter.get(NEG_A)));
        oldMid.put(NEG_B, new LiquidJournal.State(1, 1, oldAfter.get(NEG_B)));
        var newFinalA = new LiquidJournal.State(2, 2, newAfter.get(NEG_A));
        var newRoot = restart.planRecovery(NEG_A, Map.of(NEG_A, newGen.get(NEG_A)), 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, newRoot.status());
        assertEquals(Map.of(NEG_A, newFinalA), newRoot.updates());
        var oldRoot = restart.planRecovery(NEG_A, old, 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, oldRoot.status());
        assertEquals(oldMid, oldRoot.updates());
        Map<BlockPos, LiquidJournal.State> mixed = new LinkedHashMap<>();
        mixed.put(NEG_A, newGen.get(NEG_A));
        mixed.put(NEG_B, old.get(NEG_B));
        var conflict = restart.planRecovery(NEG_B, mixed, 10);
        assertEquals(LiquidJournal.RecoveryStatus.CONFLICT, conflict.status());
        assertTrue(conflict.updates().isEmpty());
        var newOnly = restart.planRecovery(NEG_A, mixed, 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, newOnly.status());
        assertEquals(Map.of(NEG_A, newFinalA), newOnly.updates());
        var missing = restart.planRecovery(NEG_A, Map.of(NEG_A, old.get(NEG_A)), 10);
        assertEquals(LiquidJournal.RecoveryStatus.MISSING, missing.status());
        assertEquals(List.of(NEG_B), missing.missing());
        assertTrue(missing.updates().isEmpty());
        System.out.println("PLAN generation newOnly=" + newOnly.updates() + " conflict=" + conflict.status()
                + " oldRootRev=" + oldRoot.updates().get(NEG_A).revision());
    }

    @Test
    void planRecoveryBudgetAndDamagedFrames() throws IOException {
        Path path = dir.resolve("plan-budget.wal");
        Map<BlockPos, LiquidJournal.State> old = beforeStates();
        Map<BlockPos, ContentCell> first = new LinkedHashMap<>();
        first.put(WEST, new ContentCell(1.1, mixed(1.0, 0.4, 0.0), 345.0));
        first.put(CENTER, new ContentCell(1.3, mixed(0.0, 1.2, 0.4), 355.0));
        Map<BlockPos, LiquidJournal.State> firstBefore = new LinkedHashMap<>();
        firstBefore.put(WEST, old.get(WEST));
        firstBefore.put(CENTER, old.get(CENTER));
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(firstBefore, first));
        long firstEnd = Files.size(path);
        Map<BlockPos, LiquidJournal.State> secondBefore = new LinkedHashMap<>();
        secondBefore.put(WEST, new LiquidJournal.State(1, 1, first.get(WEST)));
        secondBefore.put(CENTER, new LiquidJournal.State(1, 1, first.get(CENTER)));
        secondBefore.put(EAST, old.get(EAST));
        Map<BlockPos, ContentCell> second = new LinkedHashMap<>();
        second.put(WEST, new ContentCell(1.4, mixed(0.4, 0.8, 0.2), 365.0));
        second.put(CENTER, new ContentCell(1.6, mixed(0.3, 0.0, 1.1), 375.0));
        second.put(EAST, new ContentCell(1.9, mixed(0.9, 0.5, 0.7), 385.0));
        assertEquals(2, journal.commit(secondBefore, second));
        byte[] full = Files.readAllBytes(path);
        var restart = new LiquidJournal(path);
        var budgetZero = restart.planRecovery(WEST, old, 0);
        assertEquals(LiquidJournal.RecoveryStatus.BUDGET, budgetZero.status());
        assertTrue(budgetZero.updates().isEmpty());
        var budgetOne = restart.planRecovery(WEST, old, 1);
        assertEquals(LiquidJournal.RecoveryStatus.BUDGET, budgetOne.status());
        assertTrue(budgetOne.updates().isEmpty());
        var budgetTwo = restart.planRecovery(WEST, old, 2);
        assertEquals(LiquidJournal.RecoveryStatus.READY, budgetTwo.status());
        Map<BlockPos, LiquidJournal.State> expected = new LinkedHashMap<>();
        expected.put(WEST, new LiquidJournal.State(1, 2, second.get(WEST)));
        expected.put(CENTER, new LiquidJournal.State(1, 2, second.get(CENTER)));
        expected.put(EAST, new LiquidJournal.State(1, 2, second.get(EAST)));
        assertEquals(expected, budgetTwo.updates());
        Path damaged = dir.resolve("plan-budget-damaged.wal");
        int secondSize = full.length - (int) firstEnd;
        Map<BlockPos, LiquidJournal.State> firstExpected = new LinkedHashMap<>();
        firstExpected.put(WEST, new LiquidJournal.State(1, 1, first.get(WEST)));
        firstExpected.put(CENTER, new LiquidJournal.State(1, 1, first.get(CENTER)));
        for (int extra : List.of(0, 1, 15, 16, secondSize - 1)) {
            Files.write(damaged, Arrays.copyOf(full, (int) firstEnd + extra));
            var truncated = new LiquidJournal(damaged);
            var recovered = truncated.planRecovery(WEST, old, 10);
            assertEquals(LiquidJournal.RecoveryStatus.READY, recovered.status());
            assertEquals(firstExpected, recovered.updates());
            var eastOnly = truncated.planRecovery(EAST, old, 10);
            assertEquals(LiquidJournal.RecoveryStatus.READY, eastOnly.status());
            assertEquals(Map.of(EAST, old.get(EAST)), eastOnly.updates());
        }
        for (int offset : List.of(0, 4, 8, 12)) {
            byte[] badSecond = full.clone();
            badSecond[(int) firstEnd + offset] ^= 1;
            Files.write(damaged, badSecond);
            var failed = new LiquidJournal(damaged);
            var unavailable = failed.planRecovery(WEST, old, 10);
            assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, unavailable.status());
            assertTrue(unavailable.updates().isEmpty());
            assertEquals(0, failed.commit(secondBefore, second));
            assertArrayEquals(badSecond, Files.readAllBytes(damaged));
        }
        byte[] badPayload = full.clone();
        badPayload[badPayload.length - 1] ^= 1;
        Files.write(damaged, badPayload);
        var failedPayload = new LiquidJournal(damaged);
        var unavailablePayload = failedPayload.planRecovery(WEST, old, 10);
        assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, unavailablePayload.status());
        assertTrue(unavailablePayload.updates().isEmpty());
        byte[] badFirst = full.clone();
        badFirst[0] ^= 1;
        Files.write(damaged, badFirst);
        var unavailableFirst = new LiquidJournal(damaged).planRecovery(WEST, old, 10);
        assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, unavailableFirst.status());
        assertTrue(unavailableFirst.updates().isEmpty());
        System.out.println("PLAN budget zero=" + budgetZero.status() + " one=" + budgetOne.status()
                + " two=" + budgetTwo.status() + " tailCuts=5 damaged=6");
    }

    @Test
    void planRecoveryAfterCompactionRetainsUnconfirmedMembers() throws IOException {
        Path path = dir.resolve("plan-compact.wal");
        List<BlockPos> positions = List.of(WEST, CENTER, EAST);
        Map<BlockPos, LiquidJournal.State> old = beforeStates();
        ContentCell w1 = new ContentCell(1.2, mixed(1.0, 0.5, 0.0), 350.0);
        ContentCell c1 = new ContentCell(1.4, mixed(0.0, 1.2, 0.5), 365.0);
        ContentCell w2 = new ContentCell(1.6, mixed(0.5, 0.5, 0.8), 390.0);
        ContentCell c2 = new ContentCell(1.8, mixed(1.1, 0.0, 0.9), 405.0);
        ContentCell e2 = new ContentCell(2.1, mixed(0.2, 1.3, 0.6), 415.0);
        Map<BlockPos, ContentCell> first = new LinkedHashMap<>();
        first.put(WEST, w1);
        first.put(CENTER, c1);
        Map<BlockPos, LiquidJournal.State> firstBefore = new LinkedHashMap<>();
        firstBefore.put(WEST, old.get(WEST));
        firstBefore.put(CENTER, old.get(CENTER));
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(firstBefore, first));
        Map<BlockPos, LiquidJournal.State> secondBefore = new LinkedHashMap<>();
        secondBefore.put(WEST, new LiquidJournal.State(1, 1, w1));
        secondBefore.put(CENTER, new LiquidJournal.State(1, 1, c1));
        secondBefore.put(EAST, old.get(EAST));
        Map<BlockPos, ContentCell> second = new LinkedHashMap<>();
        second.put(WEST, w2);
        second.put(CENTER, c2);
        second.put(EAST, e2);
        assertEquals(2, journal.commit(secondBefore, second));
        long size = Files.size(path);
        var restart = new LiquidJournal(path);
        restart.acknowledgeLoaded(WEST, new LiquidJournal.State(1, 2, w2));
        restart.acknowledgeLoaded(CENTER, new LiquidJournal.State(1, 1, c1));
        restart.compact();
        long compactedSize = Files.size(path);
        assertTrue(compactedSize < size);
        var compacted = new LiquidJournal(path);
        assertEquals(3, compacted.nextGeneration());
        Map<BlockPos, LiquidJournal.State> finalStates = new LinkedHashMap<>();
        finalStates.put(WEST, new LiquidJournal.State(1, 2, w2));
        finalStates.put(CENTER, new LiquidJournal.State(1, 2, c2));
        finalStates.put(EAST, new LiquidJournal.State(1, 2, e2));
        int checked = 0;
        for (int mask = 0; mask < 8; mask++) {
            Map<BlockPos, LiquidJournal.State> disk = new LinkedHashMap<>();
            disk.put(WEST, (mask & 1) == 0 ? new LiquidJournal.State(1, 1, w1) : finalStates.get(WEST));
            disk.put(CENTER, (mask & 2) == 0 ? new LiquidJournal.State(1, 1, c1) : finalStates.get(CENTER));
            disk.put(EAST, (mask & 4) == 0 ? old.get(EAST) : finalStates.get(EAST));
            for (BlockPos root : List.of(CENTER, EAST)) {
                for (var variant : mapVariants(disk, positions)) {
                    var plan = new LiquidJournal(path).planRecovery(root, variant, 10);
                    assertEquals(LiquidJournal.RecoveryStatus.READY, plan.status());
                    assertEquals(finalStates, plan.updates());
                    checked++;
                }
            }
        }
        assertEquals(8 * 2 * 4, checked);
        Map<BlockPos, LiquidJournal.State> missingDisk = new LinkedHashMap<>();
        missingDisk.put(CENTER, new LiquidJournal.State(1, 1, c1));
        missingDisk.put(EAST, old.get(EAST));
        var missing = compacted.planRecovery(EAST, missingDisk, 10);
        assertEquals(LiquidJournal.RecoveryStatus.MISSING, missing.status());
        assertEquals(List.of(WEST), missing.missing());
        assertTrue(missing.updates().isEmpty());
        Map<BlockPos, LiquidJournal.State> replaced = new LinkedHashMap<>();
        replaced.put(WEST, new LiquidJournal.State(2, 2, w2));
        replaced.put(CENTER, new LiquidJournal.State(1, 1, c1));
        replaced.put(EAST, old.get(EAST));
        var conflict = compacted.planRecovery(EAST, replaced, 10);
        assertEquals(LiquidJournal.RecoveryStatus.CONFLICT, conflict.status());
        assertTrue(conflict.updates().isEmpty());
        Map<BlockPos, LiquidJournal.State> staleCenter = new LinkedHashMap<>();
        staleCenter.put(WEST, new LiquidJournal.State(1, 1, w1));
        staleCenter.put(CENTER, old.get(CENTER));
        staleCenter.put(EAST, old.get(EAST));
        var dropped = compacted.planRecovery(EAST, staleCenter, 10);
        assertEquals(LiquidJournal.RecoveryStatus.CONFLICT, dropped.status());
        assertTrue(dropped.updates().isEmpty());
        System.out.println("PLAN compact sizeBefore=" + size + " sizeAfter=" + compactedSize
                + " checked=" + checked + " missing=" + missing.missing()
                + " staleCenter=" + dropped.status());
    }

    @Test
    void recoverThreeFramesAcrossSpeciesLoadOrdersAndDamagedTails() throws IOException {
        Path path = dir.resolve("recover-three.wal");
        List<BlockPos> positions = List.of(WEST, CENTER, EAST);
        Map<BlockPos, LiquidJournal.State> s0 = beforeStates();
        Map<BlockPos, ContentCell> first = afterCells();
        Map<BlockPos, ContentCell> second = new LinkedHashMap<>();
        second.put(WEST, new ContentCell(1.1, mixed(0.3, 1.7, 0.2), 410.0));
        second.put(CENTER, new ContentCell(1.6, mixed(0.6, 0.1, 1.8), 430.0));
        second.put(EAST, new ContentCell(2.2, mixed(1.1, 0.9, 0.0), 450.0));
        Map<BlockPos, ContentCell> third = new LinkedHashMap<>();
        third.put(WEST, new ContentCell(1.9, mixed(0.8, 0.4, 1.3), 465.0));
        third.put(CENTER, new ContentCell(0.9, mixed(1.4, 0.0, 0.6), 485.0));
        third.put(EAST, new ContentCell(2.8, mixed(0.2, 1.6, 1.5), 505.0));
        Map<BlockPos, LiquidJournal.State> s1 = advanceStates(first, 1, positions);
        Map<BlockPos, LiquidJournal.State> s2 = advanceStates(second, 2, positions);
        Map<BlockPos, LiquidJournal.State> s3 = advanceStates(third, 3, positions);
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(s0, first));
        long firstEnd = Files.size(path);
        assertEquals(2, journal.commit(s1, second));
        long secondEnd = Files.size(path);
        assertEquals(3, journal.commit(s2, third));
        byte[] full = Files.readAllBytes(path);
        List<List<BlockPos>> orders = orders(positions);
        int checked = 0;
        for (int mask = 0; mask < 64; mask++) {
            Map<BlockPos, LiquidJournal.State> disk = new LinkedHashMap<>();
            int code = mask;
            for (BlockPos pos : positions) {
                int choice = code % 4;
                code /= 4;
                LiquidJournal.State state = switch (choice) {
                    case 0 -> s0.get(pos);
                    case 1 -> s1.get(pos);
                    case 2 -> s2.get(pos);
                    default -> s3.get(pos);
                };
                disk.put(pos, state);
            }
            for (List<BlockPos> order : orders) {
                var restart = new LiquidJournal(path);
                for (BlockPos pos : order) {
                    var saved = disk.get(pos);
                    var recovered = restart.recover(pos, saved);
                    assertEquals(s3.get(pos), recovered);
                    assertEquals(3, recovered.revision());
                    if (saved.revision() == 3) {
                        assertSame(saved, recovered);
                    }
                }
                checked++;
            }
        }
        assertEquals(64 * 6, checked);
        Path tail = dir.resolve("recover-three-tail.wal");
        int thirdSize = full.length - (int) secondEnd;
        for (int extra : List.of(0, 1, 15, 16, thirdSize - 1)) {
            Files.write(tail, Arrays.copyOf(full, (int) secondEnd + extra));
            var truncated = new LiquidJournal(tail);
            assertEquals(3, truncated.nextGeneration());
            for (BlockPos pos : positions) {
                var recovered = truncated.recover(pos, s0.get(pos));
                assertEquals(s2.get(pos), recovered);
                assertEquals(2, recovered.revision());
                assertSame(s2.get(pos), truncated.recover(pos, s2.get(pos)));
            }
            System.out.println("WAL3 truncatedTail extra=" + extra + " recoverRev=2 nextGen=" + truncated.nextGeneration());
        }
        for (int offset : List.of(0, 4, 8, 12, thirdSize - 1)) {
            byte[] damagedBytes = full.clone();
            damagedBytes[(int) secondEnd + offset] ^= 1;
            Files.write(tail, damagedBytes);
            var damaged = new LiquidJournal(tail);
            assertEquals(0, damaged.commit(s2, third));
            assertArrayEquals(damagedBytes, Files.readAllBytes(tail));
            for (BlockPos pos : positions) {
                assertSame(s0.get(pos), damaged.recover(pos, s0.get(pos)));
                assertSame(s2.get(pos), damaged.recover(pos, s2.get(pos)));
            }
            var unavailable = damaged.planRecovery(WEST, new LinkedHashMap<>(s0), 10);
            assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, unavailable.status());
            assertTrue(unavailable.updates().isEmpty());
            System.out.println("WAL3 corruptTail offset=" + offset + " recover=unchanged plan=UNAVAILABLE commit=0");
        }
        for (BlockPos pos : positions) {
            System.out.println("WAL3 cells pos=" + pos.getX() + "," + pos.getY() + "," + pos.getZ()
                    + " beforeMol=" + s0.get(pos).cell().totalMoles()
                    + " beforeRev=" + s0.get(pos).revision()
                    + " afterMol=" + s3.get(pos).cell().totalMoles()
                    + " afterRev=" + s3.get(pos).revision());
        }
        System.out.println("WAL3 threeFrames firstEnd=" + firstEnd + " secondEnd=" + secondEnd
                + " orders=6 diskCombinations=64 checked=" + checked);
    }

    @Test
    void recoverThirdFrameConflictKeepsOriginalWithoutPartialReplay() {
        Path path = dir.resolve("recover-conflict3.wal");
        List<BlockPos> positions = List.of(WEST, CENTER, EAST);
        Map<BlockPos, LiquidJournal.State> s0 = beforeStates();
        Map<BlockPos, ContentCell> first = afterCells();
        Map<BlockPos, ContentCell> second = new LinkedHashMap<>();
        second.put(WEST, new ContentCell(1.2, mixed(0.4, 1.3, 0.6), 410.0));
        second.put(CENTER, new ContentCell(1.7, mixed(0.2, 0.7, 1.4), 430.0));
        second.put(EAST, new ContentCell(2.3, mixed(1.0, 0.2, 1.1), 450.0));
        Map<BlockPos, LiquidJournal.State> s1 = advanceStates(first, 1, positions);
        Map<BlockPos, LiquidJournal.State> s2 = advanceStates(second, 2, positions);
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(s0, first));
        assertEquals(2, journal.commit(s1, second));
        Map<BlockPos, LiquidJournal.State> thirdBefore = new LinkedHashMap<>();
        thirdBefore.put(WEST, new LiquidJournal.State(1, 2,
                new ContentCell(9.0, mixed(0.0, 0.0, 9.0), 500.0)));
        thirdBefore.put(CENTER, new LiquidJournal.State(1, 2, second.get(CENTER)));
        thirdBefore.put(EAST, new LiquidJournal.State(1, 2, second.get(EAST)));
        Map<BlockPos, ContentCell> thirdAfter = new LinkedHashMap<>();
        thirdAfter.put(WEST, new ContentCell(1.9, mixed(0.8, 0.4, 1.3), 465.0));
        thirdAfter.put(CENTER, new ContentCell(0.9, mixed(1.4, 0.0, 0.6), 485.0));
        thirdAfter.put(EAST, new ContentCell(2.8, mixed(0.2, 1.6, 1.5), 505.0));
        assertEquals(3, journal.commit(thirdBefore, thirdAfter));
        Map<BlockPos, LiquidJournal.State> s3 = advanceStates(thirdAfter, 3, positions);
        for (List<BlockPos> order : orders(positions)) {
            var restart = new LiquidJournal(path);
            for (BlockPos pos : order) {
                var saved = s0.get(pos);
                var recovered = restart.recover(pos, saved);
                if (pos.equals(WEST)) {
                    assertSame(saved, recovered);
                    assertEquals(0, recovered.revision());
                    assertEquals(s0.get(pos).cell().totalMoles(), recovered.cell().totalMoles(), EPS);
                    assertSame(s1.get(pos), restart.recover(pos, s1.get(pos)));
                    assertSame(s2.get(pos), restart.recover(pos, s2.get(pos)));
                } else {
                    assertEquals(s3.get(pos), recovered);
                    assertEquals(3, recovered.revision());
                }
            }
        }
        for (BlockPos pos : positions) {
            var before = s0.get(pos);
            var result = new LiquidJournal(path).recover(pos, before);
            System.out.println("WAL3 conflict pos=" + pos.getX() + "," + pos.getY() + "," + pos.getZ()
                    + " savedMol=" + before.cell().totalMoles()
                    + " savedRev=" + before.revision()
                    + " resultMol=" + result.cell().totalMoles()
                    + " resultRev=" + result.revision());
        }
        var plan = new LiquidJournal(path).planRecovery(WEST, s0, 10);
        assertEquals(LiquidJournal.RecoveryStatus.CONFLICT, plan.status());
        assertTrue(plan.updates().isEmpty());
        System.out.println("WAL3 conflictPlan=" + plan.status());
    }

    @Test
    void corruptPrefixWithTruncatedTailKeepsOriginalStatesAndBlocksAppend() throws IOException {
        Path path = dir.resolve("corrupt-prefix-truncated-tail.wal");
        List<BlockPos> positions = List.of(WEST, CENTER, EAST);
        Map<BlockPos, LiquidJournal.State> s0 = beforeStates();
        Map<BlockPos, ContentCell> first = afterCells();
        Map<BlockPos, ContentCell> second = new LinkedHashMap<>();
        second.put(WEST, new ContentCell(1.1, mixed(0.3, 1.7, 0.2), 410.0));
        second.put(CENTER, new ContentCell(1.6, mixed(0.6, 0.1, 1.8), 430.0));
        second.put(EAST, new ContentCell(2.2, mixed(1.1, 0.9, 0.0), 450.0));
        Map<BlockPos, ContentCell> third = new LinkedHashMap<>();
        third.put(WEST, new ContentCell(1.9, mixed(0.8, 0.4, 1.3), 465.0));
        third.put(CENTER, new ContentCell(0.9, mixed(1.4, 0.0, 0.6), 485.0));
        third.put(EAST, new ContentCell(2.8, mixed(0.2, 1.6, 1.5), 505.0));
        Map<BlockPos, LiquidJournal.State> s1 = advanceStates(first, 1, positions);
        Map<BlockPos, LiquidJournal.State> s2 = advanceStates(second, 2, positions);
        var journal = new LiquidJournal(path);
        assertEquals(1, journal.commit(s0, first));
        long firstEnd = Files.size(path);
        assertEquals(2, journal.commit(s1, second));
        long secondEnd = Files.size(path);
        assertEquals(3, journal.commit(s2, third));
        byte[] full = Files.readAllBytes(path);
        int thirdSize = full.length - (int) secondEnd;
        for (int extra : List.of(0, 1, 15, 16, thirdSize - 1)) {
            byte[] combined = Arrays.copyOf(full, (int) secondEnd + extra);
            combined[(int) firstEnd + 12] ^= 1;
            Files.write(path, combined);
            var damaged = new LiquidJournal(path);
            assertEquals(0, damaged.commit(s2, third));
            assertArrayEquals(combined, Files.readAllBytes(path));
            for (BlockPos pos : positions) {
                assertSame(s0.get(pos), damaged.recover(pos, s0.get(pos)));
                assertSame(s1.get(pos), damaged.recover(pos, s1.get(pos)));
                assertSame(s2.get(pos), damaged.recover(pos, s2.get(pos)));
            }
            var unavailable = damaged.planRecovery(WEST, s0, 10);
            assertEquals(LiquidJournal.RecoveryStatus.UNAVAILABLE, unavailable.status());
            assertTrue(unavailable.updates().isEmpty());
            assertTrue(unavailable.missing().isEmpty());
        }
    }

    @Test
    void commitRejectsMoreThanSixtyFourMembersAndAcceptsSixtyFour() throws IOException {
        Path path = dir.resolve("budget-members.wal");
        var journal = new LiquidJournal(path);
        Map<BlockPos, LiquidJournal.State> before = new LinkedHashMap<>();
        Map<BlockPos, ContentCell> after = new LinkedHashMap<>();
        for (int i = 0; i < 65; i++) {
            BlockPos pos = new BlockPos(i, 64, 0);
            before.put(pos, new LiquidJournal.State(1, 0, FULL));
            after.put(pos, LOW);
        }
        assertEquals(0, journal.commit(before, after));
        assertFalse(Files.exists(path));
        Map<BlockPos, LiquidJournal.State> sixtyFourBefore = new LinkedHashMap<>();
        Map<BlockPos, ContentCell> sixtyFourAfter = new LinkedHashMap<>();
        for (int i = 0; i < 64; i++) {
            BlockPos pos = new BlockPos(i, 64, 0);
            sixtyFourBefore.put(pos, before.get(pos));
            sixtyFourAfter.put(pos, after.get(pos));
        }
        assertEquals(1, journal.commit(sixtyFourBefore, sixtyFourAfter));
        assertTrue(Files.size(path) > 0);
        var plan = new LiquidJournal(path).planRecovery(new BlockPos(0, 64, 0), sixtyFourBefore, 10);
        assertEquals(LiquidJournal.RecoveryStatus.READY, plan.status());
        assertEquals(64, plan.updates().size());
        assertEquals(new LiquidJournal.State(1, 1, LOW), plan.updates().get(new BlockPos(63, 64, 0)));
        assertTrue(plan.missing().isEmpty());
    }

    @Test
    void commitRejectsEmptyMismatchedEmptyAfterAndFutureRevisionInputs() throws IOException {
        Path path = dir.resolve("reject-inputs.wal");
        var journal = new LiquidJournal(path);
        Map<BlockPos, LiquidJournal.State> before = Map.of(LEFT, L, RIGHT, R);
        Map<BlockPos, ContentCell> after = Map.of(LEFT, MID, RIGHT, MID);
        assertEquals(0, journal.commit(Map.of(), Map.of()));
        assertEquals(0, journal.commit(before, Map.of(LEFT, MID)));
        assertEquals(0, journal.commit(before, Map.of(LEFT, MID, RIGHT, ContentCell.EMPTY)));
        assertEquals(0, journal.commit(Map.of(LEFT, new LiquidJournal.State(1, 5, FULL), RIGHT, R), after));
        assertFalse(Files.exists(path));
        assertEquals(1, journal.commit(before, after));
        assertTrue(Files.exists(path));
        var recovered = new LiquidJournal(path).recover(LEFT, L);
        assertEquals(new LiquidJournal.State(1, 1, MID), recovered);
    }

    private static Map<BlockPos, LiquidJournal.State> advanceStates(
            Map<BlockPos, ContentCell> cells, long revision, List<BlockPos> positions) {
        Map<BlockPos, LiquidJournal.State> states = new LinkedHashMap<>();
        for (BlockPos pos : positions) {
            states.put(pos, new LiquidJournal.State(1, revision, cells.get(pos)));
        }
        return states;
    }

    private static List<Map<BlockPos, LiquidJournal.State>> mapVariants(
            Map<BlockPos, LiquidJournal.State> source, List<BlockPos> positions) {
        List<Map<BlockPos, LiquidJournal.State>> variants = new ArrayList<>();
        Map<BlockPos, LiquidJournal.State> forward = new LinkedHashMap<>();
        for (BlockPos pos : positions) {
            forward.put(pos, source.get(pos));
        }
        variants.add(forward);
        Map<BlockPos, LiquidJournal.State> reverse = new LinkedHashMap<>();
        for (int i = positions.size() - 1; i >= 0; i--) {
            reverse.put(positions.get(i), source.get(positions.get(i)));
        }
        variants.add(reverse);
        variants.add(new HashMap<>(forward));
        variants.add(new TreeMap<>(forward));
        return variants;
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
