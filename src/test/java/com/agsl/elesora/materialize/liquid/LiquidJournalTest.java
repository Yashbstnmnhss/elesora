package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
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
}
