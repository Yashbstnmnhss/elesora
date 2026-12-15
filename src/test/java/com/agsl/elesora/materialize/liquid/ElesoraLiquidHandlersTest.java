package com.agsl.elesora.materialize.liquid;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElesoraLiquidHandlersTest {
    private static String source() throws Exception {
        Path source = Path.of("src/main/java/com/agsl/elesora/Elesora.java");
        Assumptions.assumeTrue(Files.isRegularFile(source),
                "source tree not available from " + Path.of(".").toAbsolutePath());
        return Files.readString(source, StandardCharsets.UTF_8);
    }

    private static String listener(String text, String marker, String required) {
        int from = 0;
        while (true) {
            int start = text.indexOf(marker, from);
            assertTrue(start >= 0, "missing listener: " + marker);
            int end = text.indexOf("NeoForge.EVENT_BUS.addListener", start + marker.length());
            String body = end < 0 ? text.substring(start) : text.substring(start, end);
            if (body.contains(required)) {
                return body;
            }
            from = start + marker.length();
        }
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
    void bothPlaceHandlersAgreeOnWaterloggableTargets() throws Exception {
        String text = source();
        String notify = listener(text, "BlockEvent.NeighborNotifyEvent event) -> {",
                "ContentField");
        String place = listener(text, "BlockEvent.EntityPlaceEvent event) -> {",
                "ContentField");

        assertTrue(notify.contains("LiquidFieldManager.canHold(level, pos)"),
                "notify handler must keep cells that the placed block can hold");
        assertEquals(1, occurrences(notify, "LiquidFieldManager.spill("),
                "notify handler must spill at most once");
        assertTrue(place.contains("canHold(placed, event.getPos())"),
                "place handler must keep cells that the placed block can hold");
        assertEquals(1, occurrences(place, "LiquidFieldManager.spill("),
                "place handler must spill at most once");
    }

    @Test
    void conversionBranchSyncsTheFieldExactlyOnce() throws Exception {
        String notify = listener(source(), "BlockEvent.NeighborNotifyEvent event) -> {",
                "isAir()");
        int start = notify.indexOf("if (level.getBlockState(pos).isAir())");
        int end = notify.indexOf("LiquidFieldManager.canHold(level, pos)");

        assertTrue(start >= 0, "missing conversion branch");
        assertTrue(end > start, "missing notify branch after conversion");
        assertEquals(1, occurrences(notify.substring(start, end),
                        "LiquidFieldManager.sync(level, pos)"),
                "conversion must sync the field payload exactly once");
    }
}
