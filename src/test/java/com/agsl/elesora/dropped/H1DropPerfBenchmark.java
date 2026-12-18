package com.agsl.elesora.dropped;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1DropPerfBenchmark {
    private static final int ITEMS_PER_DEVICE = 8;
    private static final int ROUNDS = 5;
    private static final int WARMUP = 2000;
    private static final int[] DEVICES = {1, 8, 32, 128};
    private static final int[] OBSERVERS = {1, 2, 4, 8};
    private static final String RAW = "build/h1-drop-perf-raw.json";
    private static final String TEXT = "build/h1-drop-perf-junit.txt";

    private record Entry(int stackCount) {
    }

    private record Scenario(int devices, int observers, int entries, long min, long p50,
                            long p95, long p99, long max, double mean, long iterations) {
    }

    private static int oracle(int count, int maxWeight) {
        int c = Math.min(count, maxWeight);
        if (c <= 0) {
            return 0;
        }
        return (int) Math.ceil((double) c / (double) maxWeight * 15.0);
    }

    private static long scan(List<Entry> entries, int observers) {
        long sum = 0L;
        for (int observer = 0; observer < observers; observer++) {
            for (Entry entry : entries) {
                sum += entry.stackCount();
            }
        }
        return sum;
    }

    private static long percentile(long[] sorted, double fraction) {
        int index = (int) Math.ceil(fraction * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, index))];
    }

    private static double mean(long[] values) {
        double sum = 0.0;
        for (long value : values) {
            sum += value;
        }
        return sum / values.length;
    }

    private static String fixed(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    @Test
    void signalOracleAndScanBenchmark() throws IOException {
        assertEquals(0, oracle(0, 15));
        assertEquals(1, oracle(1, 15));
        assertEquals(10, oracle(10, 15));
        assertEquals(15, oracle(16, 15));
        assertEquals(1, oracle(10, 150));
        assertEquals(2, oracle(11, 150));
        assertEquals(15, oracle(150, 150));

        List<Scenario> rows = new ArrayList<>();
        long sink = 0L;
        for (int devices : DEVICES) {
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < devices * ITEMS_PER_DEVICE; i++) {
                entries.add(new Entry(1 + (i % 8)));
            }
            for (int observers : OBSERVERS) {
                int iterations = devices <= 8 ? 20000 : devices <= 32 ? 6000 : 1500;
                for (int warm = 0; warm < WARMUP; warm++) {
                    sink += scan(entries, observers);
                }
                long[] samples = new long[ROUNDS];
                for (int round = 0; round < ROUNDS; round++) {
                    long start = System.nanoTime();
                    for (int i = 0; i < iterations; i++) {
                        sink += scan(entries, observers);
                    }
                    samples[round] = (System.nanoTime() - start) / iterations;
                }
                long[] sorted = samples.clone();
                Arrays.sort(sorted);
                rows.add(new Scenario(devices, observers, devices * ITEMS_PER_DEVICE * observers,
                        sorted[0], percentile(sorted, 0.5), percentile(sorted, 0.95),
                        percentile(sorted, 0.99), sorted[sorted.length - 1], mean(samples), iterations));
            }
        }
        assertTrue(sink > 0L);

        StringBuilder text = new StringBuilder();
        text.append("H1DROPPERF_JUNIT java=").append(System.getProperty("java.version"))
                .append(" os=").append(System.getProperty("os.name"))
                .append(" rounds=").append(ROUNDS).append(" warmup=").append(WARMUP)
                .append(" itemsPerDevice=").append(ITEMS_PER_DEVICE).append('\n');
        StringBuilder json = new StringBuilder();
        json.append("{\"java\":").append(quote(System.getProperty("java.version")))
                .append(",\"os\":").append(quote(System.getProperty("os.name")))
                .append(",\"rounds\":").append(ROUNDS)
                .append(",\"warmup\":").append(WARMUP)
                .append(",\"itemsPerDevice\":").append(ITEMS_PER_DEVICE)
                .append(",\"scenarios\":[");
        for (int i = 0; i < rows.size(); i++) {
            Scenario row = rows.get(i);
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"devices\":").append(row.devices())
                    .append(",\"observers\":").append(row.observers())
                    .append(",\"entries\":").append(row.entries())
                    .append(",\"iterations\":").append(row.iterations())
                    .append(",\"min\":").append(row.min())
                    .append(",\"p50\":").append(row.p50())
                    .append(",\"p95\":").append(row.p95())
                    .append(",\"p99\":").append(row.p99())
                    .append(",\"max\":").append(row.max())
                    .append(",\"mean\":").append(row.mean()).append('}');
            text.append("H1DROPPERF_JUNIT devices=").append(row.devices())
                    .append(" observers=").append(row.observers())
                    .append(" entries=").append(row.entries())
                    .append(" iterations=").append(row.iterations())
                    .append(" ns_min=").append(row.min())
                    .append(" ns_p50=").append(row.p50())
                    .append(" ns_p95=").append(row.p95())
                    .append(" ns_p99=").append(row.p99())
                    .append(" ns_max=").append(row.max())
                    .append(" ns_mean=").append(fixed(row.mean()))
                    .append(" us_tick_20=").append(fixed(row.p50() / 1000.0))
                    .append(" pct_tick_20=").append(fixed(row.p50() / 50000.0 * 100.0))
                    .append(" pct_tick_10=").append(fixed(row.p50() / 100000.0 * 100.0))
                    .append(" pct_tick_60=").append(fixed(row.p50() / 16666.0 * 100.0))
                    .append('\n');
        }
        json.append("]}");

        Path raw = Path.of(RAW);
        Path txt = Path.of(TEXT);
        Files.createDirectories(raw.getParent());
        Files.writeString(raw, json.toString(), StandardCharsets.UTF_8);
        Files.writeString(txt, text.toString(), StandardCharsets.UTF_8);
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
