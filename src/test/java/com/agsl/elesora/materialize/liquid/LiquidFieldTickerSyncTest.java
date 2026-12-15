package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidFieldTickerSyncTest {
    private static String source() throws Exception {
        Path source = Path.of(
                "src/main/java/com/agsl/elesora/materialize/liquid/LiquidFieldTicker.java");
        Assumptions.assumeTrue(Files.isRegularFile(source),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        return Files.readString(source, StandardCharsets.UTF_8);
    }

    private static String methodBody(String text, String signature) {
        int start = text.indexOf(signature);
        assertTrue(start >= 0, "missing method: " + signature);
        int open = text.indexOf('{', start);
        int depth = 0;
        for (int index = open; index < text.length(); index++) {
            char current = text.charAt(index);
            if (current == '{') {
                depth++;
            } else if (current == '}') {
                depth--;
                if (depth == 0) {
                    return text.substring(open, index + 1);
                }
            }
        }
        throw new AssertionError("unbalanced method body: " + signature);
    }

    private static int occurrences(String text, String needle) {
        int count = 0;
        int index = text.indexOf(needle);
        while (index >= 0) {
            count++;
            index = text.indexOf(needle, index + needle.length());
        }
        return count;
    }

    @Test
    void everyTickerMutationPathSyncsChangedPositionsOnce() throws Exception {
        String text = source();
        String tick = methodBody(text, "public static void tick(ServerLevel level)");
        String evaporate = methodBody(text, "static void evaporate(ServerLevel level)");
        String relax = methodBody(text, "public static void relax(ServerLevel level)");
        String conduct = methodBody(text, "public static void conduct(ServerLevel level)");

        assertEquals(1, occurrences(tick, "syncChanged("),
                "reaction mutations must sync changed positions once");
        assertEquals(1, occurrences(evaporate, "syncChanged("),
                "evaporation mutations must sync changed positions once");
        assertEquals(1, occurrences(relax, "syncChanged("),
                "relax mutations must sync changed positions once");
        assertEquals(1, occurrences(conduct, "syncChanged("),
                "conduction mutations must sync changed positions once");
        assertEquals(1, occurrences(text, "LiquidFieldManager.sync("),
                "ticker must funnel all syncs through one batch helper");
        assertTrue(text.contains("LiquidFieldManager.sync(level, changed)"),
                "batch helper must pass the ordered changed positions");
        assertTrue(relax.contains("if (!differs(cell, relaxed))"),
                "relax must skip unchanged cells before marking them changed");
    }

    @Test
    void differsDetectsTemperatureThresholdCompositionAndVolume() {
        CompositionData first = new CompositionData("A",
                List.of(new ElementCount(0, 2)));
        CompositionData second = new CompositionData("B",
                List.of(new ElementCount(1, 2)));
        ContentCell base = new ContentCell(0.5, Map.of(first, 1.0), 300.0);

        assertFalse(LiquidFieldTicker.differs(base, base.withTemperature(300.0 + 5.0e-10)));
        assertTrue(LiquidFieldTicker.differs(base, base.withTemperature(300.0 + 2.0e-9)));
        assertFalse(LiquidFieldTicker.differs(base, new ContentCell(0.5, Map.of(first, 1.0), 300.0)));
        assertTrue(LiquidFieldTicker.differs(base, new ContentCell(0.4, Map.of(first, 1.0), 300.0)));
        assertTrue(LiquidFieldTicker.differs(base, new ContentCell(0.5, Map.of(second, 1.0), 300.0)));
    }
}
