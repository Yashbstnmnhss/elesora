package com.agsl.elesora.materialize;

import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.ReservoirHeat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerFluidExchangePerfTest {
    private static final String OUTPUT = "build/h1-r7-perf-junit.txt";
    private static final int ROUNDS = 5;
    private static final int PER_ROUND = 4000;

    private interface Operation {
        CompoundTag run() throws Exception;
    }

    private static ListTag changes(int id) {
        var rows = new ListTag();
        var change = new CompoundTag();
        change.putInt("slot", 1);
        var before = new CompoundTag();
        before.putInt("count", id);
        var after = new CompoundTag();
        after.putInt("count", id + 1);
        change.put("before", before);
        change.put("after", after);
        rows.add(change);
        return rows;
    }

    private static CompoundTag stack(int count) {
        var tag = new CompoundTag();
        tag.putInt("count", count);
        return tag;
    }

    private static CompoundTag history(int length) {
        CompoundTag result = new CompoundTag();
        for (int i = 0; i < length; i++) {
            result = PlayerFluidExchange.append(result, changes(i));
        }
        return result;
    }

    private static int bytes(CompoundTag tag) throws Exception {
        var out = new ByteArrayOutputStream();
        NbtIo.write(tag, new DataOutputStream(out));
        return out.size();
    }

    private static long[] bench(Operation operation) throws Exception {
        for (int i = 0; i < 4000; i++) {
            operation.run();
        }
        long[] result = new long[ROUNDS];
        for (int round = 0; round < ROUNDS; round++) {
            long start = System.nanoTime();
            for (int i = 0; i < PER_ROUND; i++) {
                operation.run();
            }
            result[round] = (System.nanoTime() - start) / PER_ROUND;
        }
        return result;
    }

    private static String stats(long[] values) {
        long min = values[0];
        long max = values[0];
        double sum = 0.0;
        for (long value : values) {
            min = Math.min(min, value);
            max = Math.max(max, value);
            sum += value;
        }
        return "ns_min=" + min + " ns_max=" + max + " ns_mean=" + (long) (sum / values.length);
    }

    private static int entries(CompoundTag history) {
        return history.getList("entries", Tag.TAG_COMPOUND).size();
    }

    private static long id(CompoundTag history, int index) {
        return history.getList("entries", Tag.TAG_COMPOUND).getCompound(index).getLong("id");
    }

    @Test
    void benchScenarios() throws Exception {
        List<String> lines = new ArrayList<>();
        lines.add("H1R7PERF rounds=" + ROUNDS + " iterations_per_round=" + PER_ROUND);

        var empty = new CompoundTag();
        long[] unrecorded = bench(() -> {
            PlayerFluidExchange.plan(empty, empty, new TreeMap<>(), index -> null);
            return PlayerFluidExchange.append(empty, changes(0));
        });
        lines.add("H1R7PERF scenario=unrecorded_chunk " + stats(unrecorded)
                + " nbt_bytes=" + bytes(PlayerFluidExchange.append(empty, changes(0)))
                + " entries=" + entries(PlayerFluidExchange.append(empty, changes(0))));

        long[] build32 = bench(() -> history(32));
        long[] build33 = bench(() -> history(33));
        lines.add("H1R7PERF scenario=exchanges_32_sequence " + stats(build32)
                + " nbt_bytes=" + bytes(history(32)) + " append_count=32");
        lines.add("H1R7PERF scenario=exchanges_33_sequence " + stats(build33)
                + " nbt_bytes=" + bytes(history(33)) + " append_count=33");

        CompoundTag at32 = history(32);
        long[] appendFrom32 = bench(() -> PlayerFluidExchange.append(at32, changes(32)));
        CompoundTag at33 = PlayerFluidExchange.append(at32, changes(32));
        lines.add("H1R7PERF scenario=exchanges_32 " + stats(appendFrom32)
                + " nbt_bytes=" + bytes(at32) + " entries=" + entries(at32)
                + " first_id=" + id(at32, 0) + " last_id=" + id(at32, entries(at32) - 1));
        lines.add("H1R7PERF scenario=exchanges_33 " + stats(appendFrom32)
                + " nbt_bytes=" + bytes(at33) + " entries=" + entries(at33)
                + " first_id=" + id(at33, 0) + " last_id=" + id(at33, entries(at33) - 1));

        CompoundTag recoverableLocal = history(2);
        CompoundTag trimmedLocal = history(1);
        long[] planCost = bench(() -> {
            PlayerFluidExchange.plan(at33, recoverableLocal, new TreeMap<>(), index -> stack(2));
            return new CompoundTag();
        });
        lines.add("H1R7PERF scenario=window32_reconcile " + stats(planCost)
                + " nbt_bytes=" + bytes(at33) + " entries_behind=31");
        assertTrue(PlayerFluidExchange.plan(at33, recoverableLocal, new TreeMap<>(), index -> stack(2)));
        assertFalse(PlayerFluidExchange.plan(at33, trimmedLocal, new TreeMap<>(), index -> stack(1)));
        assertEquals(32, entries(at32));
        assertEquals(32, entries(at33));
        assertEquals(1L, id(at32, 0));
        assertEquals(2L, id(at33, 0));
        assertEquals(33L, id(at33, 31));

        var checkpoint = new FluidCheckpoint(new ContentField(), new ReservoirHeat(), new GasSavedData(),
                new HeatLedger(), new ContentLedger());
        CompoundTag sample = history(32);
        for (int i = 0; i < 1000; i++) {
            checkpoint.record("player-" + i, sample.copy());
        }
        long[] saveCost = bench(() -> checkpoint.save(new CompoundTag(), null));
        CompoundTag saved = checkpoint.save(new CompoundTag(), null);
        long[] loadCost = bench(() -> {
            FluidCheckpoint.load(saved, null);
            return new CompoundTag();
        });
        lines.add("H1R7PERF scenario=thousand_chunks_save " + stats(saveCost)
                + " exchanges_nbt_bytes=" + bytes(saved.getCompound("exchanges"))
                + " total_nbt_bytes=" + bytes(saved) + " players=1000");
        lines.add("H1R7PERF scenario=thousand_chunks_load " + stats(loadCost)
                + " exchanges_nbt_bytes=" + bytes(saved.getCompound("exchanges"))
                + " total_nbt_bytes=" + bytes(saved) + " players=1000");
        assertEquals(sample, FluidCheckpoint.load(saved, null).history("player-999"));

        Files.createDirectories(Path.of("build"));
        Files.writeString(Path.of(OUTPUT), String.join("\n", lines) + "\n");
    }
}
