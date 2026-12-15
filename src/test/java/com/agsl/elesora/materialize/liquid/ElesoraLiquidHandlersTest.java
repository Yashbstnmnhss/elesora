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
    void breakReleaseClearsTheFocusAndSyncsOnce() throws Exception {
        String notify = listener(source(), "BlockEvent.NeighborNotifyEvent event) -> {",
                "ContentField");

        assertTrue(notify.contains("plainFluid"),
                "a plain vanilla fluid block at the focus must be treated as displaced");
        assertTrue(notify.contains("waterlogged(state)"),
                "a waterlogged carrier must keep its cell instead of being released");
        assertEquals(1, occurrences(notify, "LiquidFieldManager.sync(level, pos)"),
                "the release path must sync the field payload exactly once");
        int clear = notify.indexOf("field.put(pos, "
                + "com.agsl.elesora.materialize.liquid.ContentCell.EMPTY)");
        int convert = notify.indexOf("level.setBlock(pos, fluid, 3)");
        assertTrue(clear >= 0, "release must clear the focus cell");
        assertTrue(convert > clear,
                "release must clear the focus before converting it to a flowing block");
    }
}
