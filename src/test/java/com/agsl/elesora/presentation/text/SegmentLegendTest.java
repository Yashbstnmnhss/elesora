package com.agsl.elesora.presentation.text;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.*;

class SegmentLegendTest {
    private static final ToIntFunction<String> WIDTH = text -> text.codePointCount(0, text.length()) * 6;

    @Test
    void wrapsWithoutOverlappingOrLeavingAvailableWidth() {
        var segments = List.of(new SegmentBar.Segment(0x112233, 0.5, "A", true),
                new SegmentBar.Segment(0x445566, 0.3, "B", true),
                new SegmentBar.Segment(0x778899, 0.2, "C", true));
        var layout = SegmentLegend.arrange(segments, true, 72, WIDTH);
        assertTrue(layout.rows() <= 2);
        int previousRow = -1;
        int previousEnd = 0;
        for (var item : layout.items()) {
            int end = item.x() + (item.marker() ? 4 : 0)
                    + (item.marker() && !item.text().isEmpty() ? 3 : 0) + WIDTH.applyAsInt(item.text());
            if (previousRow == item.row()) {
                assertTrue(item.x() >= previousEnd);
            }
            assertTrue(end <= 72);
            previousRow = item.row();
            previousEnd = end;
        }
    }

    @Test
    void manySegmentsAreBoundedAndExplicitlySummarized() {
        var segments = new ArrayList<SegmentBar.Segment>();
        for (int i = 0; i < 20; i++) {
            segments.add(new SegmentBar.Segment(0x112233, 0.05, "A" + i, true));
        }
        var layout = SegmentLegend.arrange(segments, true, 100, WIDTH);
        assertEquals(2, layout.rows());
        assertTrue(layout.hidden() > 0);
        assertEquals("+" + layout.hidden(), layout.items().getLast().text());
        assertFalse(layout.items().getLast().marker());
        assertEquals(segments.size(), layout.items().stream().filter(SegmentLegend.Item::marker).count() + layout.hidden());
    }

    @Test
    void partRolesDoNotClaimPercentagesAndUnknownIsNotQuantified() {
        var segments = List.of(new SegmentBar.Segment(0x112233, 0.5, "first", true),
                new SegmentBar.Segment(0x445566, 0.5, "?", false));
        var parts = SegmentLegend.arrange(segments, false, 132, WIDTH);
        assertTrue(parts.items().stream().noneMatch(item -> item.text().contains("%")));
        var mixture = SegmentLegend.arrange(segments, true, 132, WIDTH);
        assertTrue(mixture.items().stream().filter(item -> !item.known()).noneMatch(item -> item.text().contains("%")));
    }

    @Test
    void narrowWidthsAndLongUnicodeLabelsStayBounded() {
        var segments = List.of(new SegmentBar.Segment(0x112233, 1.0, "长标签🌾长标签", true));
        for (int width = 1; width <= 132; width++) {
            var layout = SegmentLegend.arrange(segments, true, width, WIDTH);
            for (var item : layout.items()) {
                int end = item.x() + (item.marker() ? 4 : 0)
                        + (item.marker() && !item.text().isEmpty() ? 3 : 0) + WIDTH.applyAsInt(item.text());
                assertTrue(end <= width, "width=" + width);
                assertFalse(item.text().endsWith("\ud83c"));
            }
        }
    }
}
