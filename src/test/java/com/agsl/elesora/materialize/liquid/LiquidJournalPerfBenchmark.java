package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LiquidJournalPerfBenchmark {
    private static final List<BlockPos> POSITIONS = List.of(
            new BlockPos(15, 30, 0), new BlockPos(16, 30, 0),
            new BlockPos(15, 30, 1), new BlockPos(16, 30, 1));
    private static final CompositionData A = new CompositionData("perf-a", List.of(new ElementCount(0, 1, 1)));
    private static final CompositionData B = new CompositionData("perf-b", List.of(new ElementCount(1, 2, 1)));
    private static final int[] RATES = {1, 10, 100};
    private static final int WINDOWS = 40;
    private static final int RESTARTS = 5;

    @TempDir
    Path dir;

    @Test
    void measure() throws IOException {
        warmup(dir.resolve("warmup.wal"));
        StringBuilder out = new StringBuilder();
        out.append("{\n");
        out.append("  \"schema\": 1,\n");
        out.append("  \"p50Definition\": \"nearest-rank: sorted ascending, index=ceil(0.50*N)-1 clamped to [0,N-1]\",\n");
        out.append("  \"p95Definition\": \"nearest-rank: sorted ascending, index=ceil(0.95*N)-1 clamped to [0,N-1]\",\n");
        out.append("  \"java\": \"").append(System.getProperty("java.version"))
                .append("\",\n  \"os\": \"").append(System.getProperty("os.name"))
                .append("\",\n  \"windowsPerTier\": ").append(WINDOWS)
                .append(",\n  \"restartsPerTier\": ").append(RESTARTS).append(",\n");
        out.append("  \"threadAllocatedSupported\": ").append(threadAllocatedSupported()).append(",\n");
        out.append("  \"tiers\": [\n");
        for (int i = 0; i < RATES.length; i++) {
            TierResult result = runTier(dir.resolve("rate-" + RATES[i] + ".wal"), RATES[i]);
            appendTier(out, result);
            if (i < RATES.length - 1) {
                out.append(",\n");
            }
        }
        out.append("\n  ]\n}\n");
        String target = System.getenv().getOrDefault("ELESORA_PERF_OUT", "build/h1-r6-perf-raw.json");
        Path path = Path.of(target).toAbsolutePath();
        Files.createDirectories(path.getParent());
        Files.writeString(path, out.toString(), StandardCharsets.UTF_8);
        System.out.println("PERF_RAW=" + path);
    }

    private static void warmup(Path path) {
        var journal = new LiquidJournal(path);
        Map<BlockPos, LiquidJournal.State> before = initial();
        for (int n = 0; n < 8; n++) {
            Map<BlockPos, ContentCell> after = cells(n);
            long id = journal.commit(before, after);
            assertEquals(n + 1, id);
            before = advance(after, id);
        }
    }

    private TierResult runTier(Path path, int rate) throws IOException {
        warmup(dir.resolve("warmup-rate-" + rate + ".wal"));
        var journal = new LiquidJournal(path);
        Map<BlockPos, LiquidJournal.State> initialStates = initial();
        Map<BlockPos, LiquidJournal.State> before = new TreeMap<>(initialStates);
        List<Long> batchNs = new ArrayList<>();
        List<Long> windowNs = new ArrayList<>();
        List<Long> frameBytes = new ArrayList<>();
        long heapBefore = usedHeap();
        long allocBefore = threadAllocated();
        for (int w = 0; w < WINDOWS; w++) {
            long windowStart = System.nanoTime();
            for (int b = 0; b < rate; b++) {
                int n = w * rate + b;
                Map<BlockPos, ContentCell> after = cells(n);
                long beforeSize = sizeOf(path);
                long start = System.nanoTime();
                long id = journal.commit(before, after);
                long elapsed = System.nanoTime() - start;
                assertEquals(n + 1, id);
                batchNs.add(elapsed);
                frameBytes.add(Files.size(path) - beforeSize);
                before = advance(after, id);
            }
            windowNs.add(System.nanoTime() - windowStart);
        }
        long heapAfter = usedHeap();
        long allocAfter = threadAllocated();
        List<Long> restartNs = new ArrayList<>();
        for (int i = 0; i < RESTARTS; i++) {
            long start = System.nanoTime();
            var restart = new LiquidJournal(path);
            restartNs.add(System.nanoTime() - start);
            assertEquals(rate * WINDOWS + 1, restart.nextGeneration());
        }
        long compactBefore = Files.size(path);
        int planBudget = rate * WINDOWS + 1;
        var planner = new LiquidJournal(path);
        List<Long> planNsBefore = new ArrayList<>();
        Map<BlockPos, LiquidJournal.RecoveryPlan> plansBefore = new TreeMap<>();
        for (BlockPos pos : POSITIONS) {
            long start = System.nanoTime();
            plansBefore.put(pos, planner.planRecovery(pos, before, planBudget));
            planNsBefore.add(System.nanoTime() - start);
        }
        var compactor = new LiquidJournal(path);
        for (BlockPos pos : POSITIONS) {
            compactor.acknowledgeLoaded(pos, before.get(pos));
        }
        compactor.compact();
        long compactAfter = Files.size(path);
        var compacted = new LiquidJournal(path);
        List<Long> planNsAfter = new ArrayList<>();
        boolean plansAgree = true;
        for (BlockPos pos : POSITIONS) {
            long start = System.nanoTime();
            var plan = compacted.planRecovery(pos, before, planBudget);
            planNsAfter.add(System.nanoTime() - start);
            plansAgree &= plan.status() == plansBefore.get(pos).status()
                    && unchanged(plan, before) && unchanged(plansBefore.get(pos), before);
        }
        assertEquals(true, plansAgree, "compaction changed recovery plan semantics");
        for (BlockPos pos : POSITIONS) {
            assertEquals(before.get(pos), compacted.recover(pos, before.get(pos)));
        }
        BlockPos probe = POSITIONS.get(0);
        var probeState = compacted.recover(probe, initialStates.get(probe));
        boolean probeReturnsFinal = probeState.equals(before.get(probe));
        return new TierResult(rate, WINDOWS, WINDOWS * rate, batchNs, windowNs, frameBytes,
                restartNs, planNsBefore, planNsAfter, planBudget,
                heapBefore, heapAfter, allocBefore, allocAfter, compactBefore, compactAfter,
                probeReturnsFinal);
    }

    private static boolean unchanged(LiquidJournal.RecoveryPlan plan, Map<BlockPos, LiquidJournal.State> disk) {
        if (plan.status() != LiquidJournal.RecoveryStatus.READY) {
            return false;
        }
        for (var entry : plan.updates().entrySet()) {
            if (!entry.getValue().equals(disk.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    private static long sizeOf(Path path) throws IOException {
        return Files.exists(path) ? Files.size(path) : 0L;
    }

    private static Map<BlockPos, LiquidJournal.State> initial() {
        Map<BlockPos, LiquidJournal.State> states = new TreeMap<>();
        for (int i = 0; i < POSITIONS.size(); i++) {
            states.put(POSITIONS.get(i), new LiquidJournal.State(1, 0, cell(i, 0)));
        }
        return states;
    }

    private static Map<BlockPos, ContentCell> cells(int n) {
        Map<BlockPos, ContentCell> cells = new TreeMap<>();
        for (int i = 0; i < POSITIONS.size(); i++) {
            cells.put(POSITIONS.get(i), cell(i, n));
        }
        return cells;
    }

    private static ContentCell cell(int i, int n) {
        CompositionData species = n % 2 == 0 ? A : B;
        return ContentCell.of(species, 2.0 + (n % 3), 1.0 + ((n + i) % 4), 300.0 + (n % 5));
    }

    private static Map<BlockPos, LiquidJournal.State> advance(Map<BlockPos, ContentCell> after, long id) {
        Map<BlockPos, LiquidJournal.State> states = new TreeMap<>();
        for (var entry : after.entrySet()) {
            states.put(entry.getKey(), new LiquidJournal.State(1, id, entry.getValue()));
        }
        return states;
    }

    private static long usedHeap() {
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    private static boolean threadAllocatedSupported() {
        return ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean
                && bean.isThreadAllocatedMemorySupported();
    }

    private static long threadAllocated() {
        if (ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean
                && bean.isThreadAllocatedMemorySupported()) {
            return bean.getThreadAllocatedBytes(Thread.currentThread().getId());
        }
        return -1L;
    }

    private static void appendTier(StringBuilder out, TierResult r) {
        out.append("    {\n");
        out.append("      \"rate\": ").append(r.rate).append(",\n");
        out.append("      \"windows\": ").append(r.windows).append(",\n");
        out.append("      \"totalBatches\": ").append(r.totalBatches).append(",\n");
        out.append("      \"batchNs\": ").append(array(r.batchNs)).append(",\n");
        out.append("      \"windowNs\": ").append(array(r.windowNs)).append(",\n");
        out.append("      \"frameBytes\": ").append(array(r.frameBytes)).append(",\n");
        out.append("      \"restartNs\": ").append(array(r.restartNs)).append(",\n");
        out.append("      \"stats\": {\n");
        appendStat(out, "batchMs", r.batchNs, 1.0e-6);
        out.append(",\n");
        appendStat(out, "windowMs", r.windowNs, 1.0e-6);
        out.append(",\n");
        appendStat(out, "frameBytes", r.frameBytes, 1.0);
        out.append(",\n");
        appendStat(out, "restartMs", r.restartNs, 1.0e-6);
        out.append(",\n");
        appendStat(out, "planBeforeMs", r.planNsBefore, 1.0e-6);
        out.append(",\n");
        appendStat(out, "planAfterMs", r.planNsAfter, 1.0e-6);
        out.append("\n      },\n");
        out.append("      \"planBudget\": ").append(r.planBudget).append(",\n");
        out.append("      \"heapUsedBefore\": ").append(r.heapBefore).append(",\n");
        out.append("      \"heapUsedAfter\": ").append(r.heapAfter).append(",\n");
        out.append("      \"threadAllocatedBefore\": ").append(r.allocBefore).append(",\n");
        out.append("      \"threadAllocatedAfter\": ").append(r.allocAfter).append(",\n");
        out.append("      \"compactBeforeBytes\": ").append(r.compactBefore).append(",\n");
        out.append("      \"compactAfterBytes\": ").append(r.compactAfter).append(",\n");
        out.append("      \"recoverFromInitialReturnsFinal\": ").append(r.probeReturnsFinal).append(",\n");
        out.append("      \"logGrowthBytes\": ").append(r.compactBefore).append("\n");
        out.append("    }");
    }

    private static void appendStat(StringBuilder out, String name, List<Long> raw, double scale) {
        double[] values = new double[raw.size()];
        for (int i = 0; i < raw.size(); i++) {
            values[i] = raw.get(i) * scale;
        }
        Arrays.sort(values);
        out.append("        \"").append(name).append("\": {");
        out.append("\"n\": ").append(values.length);
        out.append(", \"min\": ").append(values[0]);
        out.append(", \"p50\": ").append(percentile(values, 0.50));
        out.append(", \"p95\": ").append(percentile(values, 0.95));
        out.append(", \"max\": ").append(values[values.length - 1]);
        out.append(", \"mean\": ").append(mean(values));
        out.append("}");
    }

    private static double percentile(double[] sorted, double fraction) {
        int index = (int) Math.ceil(fraction * sorted.length) - 1;
        index = Math.max(0, Math.min(sorted.length - 1, index));
        return sorted[index];
    }

    private static double mean(double[] values) {
        double sum = 0.0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.length;
    }

    private static String array(List<Long> values) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(values.get(i));
        }
        return out.append(']').toString();
    }

    private record TierResult(int rate, int windows, int totalBatches, List<Long> batchNs,
                              List<Long> windowNs, List<Long> frameBytes, List<Long> restartNs,
                              List<Long> planNsBefore, List<Long> planNsAfter, int planBudget,
                              long heapBefore, long heapAfter, long allocBefore, long allocAfter,
                              long compactBefore, long compactAfter, boolean probeReturnsFinal) {
    }
}
